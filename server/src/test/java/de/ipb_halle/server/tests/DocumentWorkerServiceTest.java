package de.ipb_halle.server.tests;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.ipb_halle.server.postgre.models.DocumentRecord;
import de.ipb_halle.server.postgre.models.DocumentRecordStatus;
import de.ipb_halle.server.postgre.repositories.DocumentRecordRepository;
import de.ipb_halle.server.services.DocumentWorkerService;
import de.ipb_halle.server.services.client.DownstreamConsumerClient;
import de.ipb_halle.server.services.client.dto.Compound;
import de.ipb_halle.server.services.client.dto.ExtractionResult;
import de.ipb_halle.server.services.exceptions.DownstreamConsumptionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("DocumentWorkerService Unit Tests")
class DocumentWorkerServiceTest {

    @Mock
    private DocumentRecordRepository documentRecordRepository;

    @Mock
    private DownstreamConsumerClient downstreamConsumerClient;

    private final ObjectMapper objectMapper = new ObjectMapper();

    // Paths created during a test, removed afterwards regardless of whether the code under test already deleted them
    private final List<Path> tempPaths = new ArrayList<>();

    @AfterEach
    void cleanupTempPaths() throws IOException {
        for (Path path : tempPaths) {
            if (Files.isDirectory(path)) {
                Files.walk(path).sorted((a, b) -> b.compareTo(a)).forEach(p -> {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException ignored) {
                        // best-effort cleanup
                    }
                });
            } else {
                Files.deleteIfExists(path);
            }
        }
    }

    private Path createTempFile() throws IOException {
        Path path = Files.createTempFile("doc-worker-test", ".pdf");
        Files.writeString(path, "content");
        tempPaths.add(path);
        return path;
    }

    private DocumentRecord pendingDocument(long id, String filePath) {
        DocumentRecord document = new DocumentRecord("test.pdf", filePath, DocumentRecordStatus.PENDING);
        document.setId(id);
        return document;
    }

    private ExtractionResult sampleExtractionResult() {
        Compound compound = new Compound("c1", "Caffeine", "CN1C=NC2=C1C(=O)N(C(=O)N2C)C",
                "1,3,7-trimethylpurine-2,6-dione", "InChI=1S/...", "RYYVLZVUVIJVGH-UHFFFAOYSA-N",
                "C8H10N4O2", 194.19, List.of("caffeine"));
        return new ExtractionResult(List.of(compound));
    }

    @Test
    @DisplayName("Should return without side effects when the document does not exist")
    void process_documentNotFound_returnsWithoutSideEffects() {
        // Arrange
        DocumentWorkerService worker = new DocumentWorkerService(documentRecordRepository, downstreamConsumerClient, objectMapper, 5, 1);
        when(documentRecordRepository.findById(99L)).thenReturn(Optional.empty());

        // Act
        worker.process(99L);

        // Assert
        verify(documentRecordRepository, never()).save(any(DocumentRecord.class));
        verifyNoInteractions(downstreamConsumerClient);
    }

    @Test
    @DisplayName("Should return without side effects when the document is not PENDING")
    void process_documentNotPending_returnsWithoutSideEffects() {
        // Arrange
        DocumentWorkerService worker = new DocumentWorkerService(documentRecordRepository, downstreamConsumerClient, objectMapper, 5, 1);
        DocumentRecord document = new DocumentRecord("test.pdf", "/tmp/already-consumed.pdf", DocumentRecordStatus.CONSUMED);
        document.setId(1L);
        when(documentRecordRepository.findById(1L)).thenReturn(Optional.of(document));

        // Act
        worker.process(1L);

        // Assert
        verify(documentRecordRepository, never()).save(any(DocumentRecord.class));
        verifyNoInteractions(downstreamConsumerClient);
    }

    @Test
    @DisplayName("Should transition DISPATCHED then CONSUMED, store the result and delete the file on success")
    void process_happyPath_transitionsDispatchedThenConsumedAndStoresResult() throws IOException {
        // Arrange
        Path filePath = createTempFile();
        DocumentWorkerService worker = new DocumentWorkerService(documentRecordRepository, downstreamConsumerClient, objectMapper, 5, 1);
        DocumentRecord document = pendingDocument(1L, filePath.toString());
        when(documentRecordRepository.findById(1L)).thenReturn(Optional.of(document));
        when(downstreamConsumerClient.consume(filePath.toString(), "test.pdf")).thenReturn(sampleExtractionResult());
        // save() mutates and returns the same instance, so snapshot the status at each call time
        List<DocumentRecordStatus> savedStatuses = new ArrayList<>();
        when(documentRecordRepository.save(any(DocumentRecord.class))).thenAnswer(invocation -> {
            DocumentRecord saved = invocation.getArgument(0);
            savedStatuses.add(saved.getStatus());
            return saved;
        });

        // Act
        worker.process(1L);

        // Assert
        assertThat(savedStatuses).containsExactly(DocumentRecordStatus.DISPATCHED, DocumentRecordStatus.CONSUMED);
        assertThat(document.getResultJson()).contains("Caffeine");
        assertThat(Files.exists(filePath)).isFalse();
    }

    @Test
    @DisplayName("Should mark the document FAILED without calling downstream when the semaphore permit cannot be acquired")
    void process_semaphoreTimeout_marksFailedWithoutCallingDownstream() {
        // Arrange: zero permits + zero wait makes tryAcquire fail immediately
        DocumentWorkerService worker = new DocumentWorkerService(documentRecordRepository, downstreamConsumerClient, objectMapper, 0, 0);
        DocumentRecord document = pendingDocument(1L, "/tmp/does-not-matter.pdf");
        when(documentRecordRepository.findById(1L)).thenReturn(Optional.of(document));

        // Act
        worker.process(1L);

        // Assert
        verifyNoInteractions(downstreamConsumerClient);
        verify(documentRecordRepository, times(2)).save(any(DocumentRecord.class));
        assertThat(document.getStatus()).isEqualTo(DocumentRecordStatus.FAILED);
    }

    @Test
    @DisplayName("Should mark the document FAILED and still delete the file when the downstream call throws")
    void process_downstreamThrows_marksFailedAndStillDeletesFile() throws IOException {
        // Arrange
        Path filePath = createTempFile();
        DocumentWorkerService worker = new DocumentWorkerService(documentRecordRepository, downstreamConsumerClient, objectMapper, 5, 1);
        DocumentRecord document = pendingDocument(1L, filePath.toString());
        when(documentRecordRepository.findById(1L)).thenReturn(Optional.of(document));
        when(downstreamConsumerClient.consume(filePath.toString(), "test.pdf"))
                .thenThrow(new DownstreamConsumptionException("extraction failed"));

        // Act
        worker.process(1L);

        // Assert
        verify(documentRecordRepository, times(2)).save(any(DocumentRecord.class));
        assertThat(document.getStatus()).isEqualTo(DocumentRecordStatus.FAILED);
        assertThat(Files.exists(filePath)).isFalse();
    }

    @Test
    @DisplayName("Should mark the document FAILED when result serialization fails")
    void process_jsonSerializationFails_marksDocumentFailed() throws Exception {
        // Arrange
        Path filePath = createTempFile();
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        when(failingMapper.writeValueAsString(any())).thenThrow(new JsonMappingException(null, "boom"));
        DocumentWorkerService worker = new DocumentWorkerService(documentRecordRepository, downstreamConsumerClient, failingMapper, 5, 1);
        DocumentRecord document = pendingDocument(1L, filePath.toString());
        when(documentRecordRepository.findById(1L)).thenReturn(Optional.of(document));
        when(downstreamConsumerClient.consume(filePath.toString(), "test.pdf")).thenReturn(sampleExtractionResult());

        // Act
        worker.process(1L);

        // Assert
        verify(documentRecordRepository, times(2)).save(any(DocumentRecord.class));
        assertThat(document.getStatus()).isEqualTo(DocumentRecordStatus.FAILED);
    }

    @Test
    @DisplayName("Should not let a file-deletion IOException mask the already-persisted outcome")
    void process_fileDeletionThrowsIOException_doesNotMaskOutcome() throws IOException {
        // Arrange: a non-empty directory as "file path" makes Files.deleteIfExists throw DirectoryNotEmptyException
        Path directory = Files.createTempDirectory("doc-worker-test-dir");
        tempPaths.add(directory);
        Path innerFile = Files.createTempFile(directory, "inner", ".txt");
        tempPaths.add(innerFile);

        DocumentWorkerService worker = new DocumentWorkerService(documentRecordRepository, downstreamConsumerClient, objectMapper, 5, 1);
        DocumentRecord document = pendingDocument(1L, directory.toString());
        when(documentRecordRepository.findById(1L)).thenReturn(Optional.of(document));
        when(downstreamConsumerClient.consume(directory.toString(), "test.pdf")).thenReturn(sampleExtractionResult());

        // Act
        assertThatCode(() -> worker.process(1L)).doesNotThrowAnyException();

        // Assert
        verify(documentRecordRepository, times(2)).save(any(DocumentRecord.class));
        assertThat(document.getStatus()).isEqualTo(DocumentRecordStatus.CONSUMED);
        assertThat(Files.exists(directory)).isTrue();
    }

    @Test
    @DisplayName("Should not throw when persisting the FAILED status also fails")
    void process_secondarySaveFailsAfterProcessingException_logsButDoesNotThrow() throws IOException {
        // Arrange
        Path filePath = createTempFile();
        DocumentWorkerService worker = new DocumentWorkerService(documentRecordRepository, downstreamConsumerClient, objectMapper, 5, 1);
        DocumentRecord document = pendingDocument(1L, filePath.toString());
        when(documentRecordRepository.findById(1L)).thenReturn(Optional.of(document));
        when(downstreamConsumerClient.consume(filePath.toString(), "test.pdf"))
                .thenThrow(new DownstreamConsumptionException("extraction failed"));
        when(documentRecordRepository.save(any(DocumentRecord.class)))
                .thenReturn(document)
                .thenThrow(new RuntimeException("database unavailable"));

        // Act & Assert
        assertThatCode(() -> worker.process(1L)).doesNotThrowAnyException();
        verify(documentRecordRepository, times(2)).save(any(DocumentRecord.class));
    }
}
