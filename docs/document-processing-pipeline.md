# Document Upload & Processing Pipeline

## 1. Overview

This feature allows a client to upload a document (PDF, CSV or plain text) which is then
asynchronously processed by a downstream extraction service to identify chemical
compounds. The upload request returns immediately (HTTP `202 Accepted`) with a tracking
record, while the actual extraction happens in the background through a poll-and-dispatch
worker pipeline.

The design favors decoupling the HTTP request lifecycle from the (potentially slow)
extraction work, using a database-backed queue (`document_records` table) instead of a
message broker.

## 2. Components

| Component | Responsibility |
|---|---|
| `DocumentUploadController` | REST entry point (`POST /api/documents/upload`). Validates the request shape and delegates to the upload service. |
| `DocumentUploadService` | Validates the file (emptiness, declared MIME type, sniffed content type), streams it to a temp directory, and persists a `DocumentRecord` with status `PENDING`. |
| `FileContentTypeDetector` | Wraps Apache Tika to sniff the real MIME type from file bytes, preventing a spoofed `Content-Type` header from bypassing validation. |
| `DocumentRecord` / `DocumentRecordStatus` | JPA entity representing a unit of work and its lifecycle state (`PENDING`, `DISPATCHED`, `CONSUMED`, `FAILED`). |
| `DocumentRecordRepository` | Spring Data repository; includes a native query to fetch the oldest `PENDING` records in batches. |
| `DocumentPollerService` | `@Scheduled` job that periodically fetches a batch of `PENDING` records and dispatches each to the worker pool. |
| `DocumentWorkerService` | `@Async` worker that drives a single document through `DISPATCHED → CONSUMED/FAILED`, calling the downstream client and cleaning up the temp file. |
| `DownstreamConsumerClient` | Base64-encodes the file and calls the FastAPI extraction service over HTTP, with `@Retryable`/`@Recover` for transient failures. |
| `AsyncConfig` | Declares the `documentWorkerExecutor` thread pool (bounded queue + `CallerRunsPolicy`) and the `RestClient` used to reach the downstream service. |

## 3. Document Lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING: upload accepted
    PENDING --> DISPATCHED: picked up by poller / worker
    DISPATCHED --> CONSUMED: downstream extraction succeeds
    DISPATCHED --> FAILED: downstream call fails after retries
    CONSUMED --> [*]
    FAILED --> [*]
```

## 4. End-to-End Flow

```mermaid
flowchart TD
    Client["Client"] -->|"POST /api/documents/upload"| Controller["DocumentUploadController"]
    Controller --> UploadService["DocumentUploadService"]
    UploadService -->|"sniff MIME type"| Tika["FileContentTypeDetector (Tika)"]
    UploadService -->|"stream to disk"| TempDisk["Temp file storage"]
    UploadService -->|"save PENDING record"| DB[("document_records (PostgreSQL)")]
    UploadService -->|"202 Accepted"| Controller
    Controller -->|"DocumentUploadResponseDTO"| Client

    Poller["DocumentPollerService (scheduled)"] -->|"findPendingDocumentsForProcessing"| DB
    Poller -->|"dispatch(documentId)"| Worker["DocumentWorkerService (@Async)"]

    Worker -->|"set DISPATCHED"| DB
    Worker -->|"acquire semaphore permit"| Semaphore["Semaphore(1)"]
    Worker -->|"consume(file)"| DownstreamClient["DownstreamConsumerClient"]
    DownstreamClient -->|"Base64 JSON POST /api/v1/extract"| FastAPI["FastAPI extraction service"]
    FastAPI -->|"ExtractionResult"| DownstreamClient
    DownstreamClient -->|"result / exception"| Worker
    Worker -->|"release permit"| Semaphore
    Worker -->|"set CONSUMED + resultJson, or FAILED"| DB
    Worker -->|"delete temp file"| TempDisk
```

## 5. Concurrency & Resilience Design

- **Decoupled queue**: the `PENDING` status in PostgreSQL acts as a lightweight job queue,
  avoiding the need for an external message broker.
- **Bounded worker pool** (`AsyncConfig#documentWorkerExecutor`): core/max pool size and
  queue capacity are all externally configurable; `CallerRunsPolicy` applies backpressure
  instead of dropping or unbounded-queuing work when the pool is saturated.
- **Downstream serialization**: a `Semaphore` (permits configurable, default `1`) ensures
  only a limited number of requests reach the downstream extraction service at a time,
  matching its own concurrency limits.
- **Retry with backoff**: `DownstreamConsumerClient#consume` is `@Retryable` on network
  and HTTP response errors (3 attempts, exponential backoff), with a `@Recover` method
  that wraps the final failure in `DownstreamConsumptionException`.
- **Timeouts**: the downstream HTTP call has a configured response timeout
  (`document.downstream.timeout-seconds`), and semaphore acquisition itself has its own
  wait bound (`document.downstream.max-wait-seconds`) to avoid workers blocking forever.
- **Cleanup guarantee**: the temp file deletion happens in a `finally` block so it runs
  regardless of success or failure of the extraction call.

## 6. Security Considerations Already in Place

- Declared `Content-Type` is cross-checked against the magic-byte-sniffed type (Apache
  Tika), preventing simple MIME spoofing.
- Upload size is bounded both at the Spring multipart level
  (`spring.servlet.multipart.max-file-size`) and handled explicitly via
  `MaxUploadSizeExceededException` → `413 Payload Too Large`.
- Files are streamed directly to disk rather than buffered fully in memory.

## 7. Known Gaps on the Road to a Production-Ready Feature

The current implementation covers the happy path and common transient failures, but a
few operational concerns would still need to be addressed before calling this complete:

- **No reconciliation for stuck/orphaned records.** If a worker crashes or is killed
  mid-pipeline, a record can remain in `DISPATCHED` indefinitely, or its backing file may
  already be deleted while the record itself is never finalized. There is no sweep job
  that detects and reconciles these "stale" or "orphaned" states.
- **No retry-count bookkeeping on the record itself.** The worker's failure comments
  reference incrementing a retry count, but `DocumentRecord` has no such field, so
  `FAILED` documents cannot be distinguished by how many attempts they already had, and
  there is no automatic re-queue of `FAILED` records.
- **No status/result query endpoint.** Clients receive a `documentId` on upload but there
  is no REST endpoint to poll the record's current status or fetch the extraction result
  once it is `CONSUMED`.
- **Open CORS policy.** `DocumentUploadController` is annotated with
  `@CrossOrigin(origins = "*")`, which is overly permissive for an authenticated,
  file-accepting endpoint.
- **No authentication/authorization check on the upload endpoint**, and no association
  between a `DocumentRecord` and the user who created it.
- **No malware/antivirus scanning** of uploaded content beyond MIME-type verification.
- **No observability layer.** There are no metrics/alerts around queue depth, processing
  latency, or failure rate, only log statements.
- **No data retention/cleanup policy** for old `CONSUMED`/`FAILED` records or their
  `resultJson` payloads.
- **No idempotency protection** against the same file being uploaded and processed
  multiple times.
- **Single-node scheduling assumption.** The scheduled poller is not coordinated across
  multiple application instances (no distributed lock), so a horizontally scaled
  deployment could have several pollers racing to dispatch the same batch.
