package de.ipb_halle.server.integration;

import de.ipb_halle.server.postgre.models.DocumentRecord;
import de.ipb_halle.server.postgre.models.DocumentRecordStatus;
import de.ipb_halle.server.postgre.repositories.DocumentRecordRepository;
import de.ipb_halle.server.services.client.DownstreamConsumerClient;
import de.ipb_halle.server.services.client.dto.Compound;
import de.ipb_halle.server.services.client.dto.ExtractionResult;
import de.ipb_halle.server.services.exceptions.DownstreamConsumptionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.Neo4jContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Exercises the real {@code @Scheduled} poller + {@code @Async} worker pipeline end-to-end
 * against a live database; the downstream HTTP client is mocked since its own
 * behavior (HTTP/retries) is covered by DownstreamConsumerClientTest/-RetryTest.
 */
@SpringBootTest(properties = {
        "document.poller.delay-ms=200",
        "document.downstream.max-wait-seconds=5",
        "feature.document-upload-enabled=true"
})
@Testcontainers
@DisplayName("Document Consumption Pipeline Integration Tests")
class DocumentConsumptionIT {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Container
    static Neo4jContainer<?> neo4j = new Neo4jContainer<>("neo4j:5");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.neo4j.uri", neo4j::getBoltUrl);
        registry.add("spring.neo4j.authentication.username", () -> "neo4j");
        registry.add("spring.neo4j.authentication.password", neo4j::getAdminPassword);
    }

    @Autowired
    private DocumentRecordRepository documentRecordRepository;

    @MockBean
    private DownstreamConsumerClient downstreamConsumerClient;

    private final List<Path> tempFiles = new ArrayList<>();

    @BeforeEach
    void setUp() {
        documentRecordRepository.deleteAll();
        reset(downstreamConsumerClient);
        tempFiles.clear();
    }

    private Path createTempFile(String suffix) throws Exception {
        Path path = Files.createTempFile("consumption-it", suffix);
        Files.writeString(path, "content");
        tempFiles.add(path);
        return path;
    }

    private ExtractionResult sampleExtractionResult() {
        Compound compound = new Compound("c1", "Caffeine", "CN1C=NC2=C1C(=O)N(C(=O)N2C)C",
                "1,3,7-trimethylpurine-2,6-dione", "InChI=1S/...", "RYYVLZVUVIJVGH-UHFFFAOYSA-N",
                "C8H10N4O2", 194.19, List.of("caffeine"));
        return new ExtractionResult(List.of(compound));
    }

    /**
     * Polls the database until the document reaches one of the given terminal statuses,
     * failing the test if the timeout elapses first.
     */
    private DocumentRecord awaitTerminalStatus(Long documentId, DocumentRecordStatus... terminalStatuses) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        List<DocumentRecordStatus> expected = List.of(terminalStatuses);
        while (System.currentTimeMillis() < deadline) {
            DocumentRecord record = documentRecordRepository.findById(documentId).orElse(null);
            if (record != null && expected.contains(record.getStatus())) {
                return record;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Document " + documentId + " did not reach a terminal status within timeout");
    }

    @Test
    @DisplayName("Should consume a PENDING document end-to-end and mark it CONSUMED with results stored")
    void consumption_pendingDocumentSuccessfullyConsumed_endsAsConsumedWithResultAndFileDeleted() throws Exception {
        // Arrange
        Path file = createTempFile(".pdf");
        DocumentRecord saved = documentRecordRepository.save(
                new DocumentRecord("test.pdf", file.toString(), DocumentRecordStatus.PENDING));
        when(downstreamConsumerClient.consume(file.toString(), "test.pdf")).thenReturn(sampleExtractionResult());

        // Act
        DocumentRecord result = awaitTerminalStatus(saved.getId(), DocumentRecordStatus.CONSUMED, DocumentRecordStatus.FAILED);

        // Assert
        assertThat(result.getStatus()).isEqualTo(DocumentRecordStatus.CONSUMED);
        assertThat(result.getResultJson()).contains("Caffeine");
        assertThat(Files.exists(file)).isFalse();
    }

    @Test
    @DisplayName("Should mark a document FAILED end-to-end when the downstream service errors out")
    void consumption_downstreamThrows_endsAsFailedAndFileDeleted() throws Exception {
        // Arrange
        Path file = createTempFile(".pdf");
        DocumentRecord saved = documentRecordRepository.save(
                new DocumentRecord("test.pdf", file.toString(), DocumentRecordStatus.PENDING));
        when(downstreamConsumerClient.consume(file.toString(), "test.pdf"))
                .thenThrow(new DownstreamConsumptionException("extraction failed"));

        // Act
        DocumentRecord result = awaitTerminalStatus(saved.getId(), DocumentRecordStatus.CONSUMED, DocumentRecordStatus.FAILED);

        // Assert
        assertThat(result.getStatus()).isEqualTo(DocumentRecordStatus.FAILED);
        assertThat(Files.exists(file)).isFalse();
    }

    @Test
    @DisplayName("Should process multiple PENDING documents independently")
    void consumption_multiplePendingDocuments_allProcessedUpToBatchSize() throws Exception {
        // Arrange
        Path file1 = createTempFile("-1.pdf");
        Path file2 = createTempFile("-2.pdf");
        Path file3 = createTempFile("-3.pdf");
        DocumentRecord doc1 = documentRecordRepository.save(new DocumentRecord("a.pdf", file1.toString(), DocumentRecordStatus.PENDING));
        DocumentRecord doc2 = documentRecordRepository.save(new DocumentRecord("b.pdf", file2.toString(), DocumentRecordStatus.PENDING));
        DocumentRecord doc3 = documentRecordRepository.save(new DocumentRecord("c.pdf", file3.toString(), DocumentRecordStatus.PENDING));
        when(downstreamConsumerClient.consume(anyString(), anyString())).thenReturn(sampleExtractionResult());

        // Act
        DocumentRecord result1 = awaitTerminalStatus(doc1.getId(), DocumentRecordStatus.CONSUMED, DocumentRecordStatus.FAILED);
        DocumentRecord result2 = awaitTerminalStatus(doc2.getId(), DocumentRecordStatus.CONSUMED, DocumentRecordStatus.FAILED);
        DocumentRecord result3 = awaitTerminalStatus(doc3.getId(), DocumentRecordStatus.CONSUMED, DocumentRecordStatus.FAILED);

        // Assert
        assertThat(List.of(result1, result2, result3))
                .allMatch(r -> r.getStatus() == DocumentRecordStatus.CONSUMED);
        verify(downstreamConsumerClient, times(3)).consume(anyString(), anyString());
    }
}
