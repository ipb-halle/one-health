package de.ipb_halle.server.tests;

import de.ipb_halle.server.config.FeatureFlags;
import de.ipb_halle.server.postgre.models.DocumentRecord;
import de.ipb_halle.server.postgre.models.DocumentRecordStatus;
import de.ipb_halle.server.postgre.repositories.DocumentRecordRepository;
import de.ipb_halle.server.services.DocumentPollerService;
import de.ipb_halle.server.services.DocumentWorkerService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("DocumentPollerService Unit Tests")
class DocumentPollerServiceTest {

    @Mock
    private DocumentRecordRepository documentRecordRepository;

    @Mock
    private DocumentWorkerService documentWorkerService;
    
    private FeatureFlags featureFlags;
    // Built manually rather than via @InjectMocks: the int batchSize ctor arg has no mock counterpart
    private DocumentPollerService documentPollerService;

    private static final int BATCH_SIZE = 20;

    @BeforeEach
    void setUp() {
        featureFlags = new FeatureFlags();
        featureFlags.setDocumentUploadEnabled(true); // Default to enabled for existing tests
    }

    private DocumentPollerService pollerWithBatchSize(int batchSize) {
        return new DocumentPollerService(documentRecordRepository, documentWorkerService, batchSize, featureFlags);
    }

    private DocumentRecord pendingDocument(long id) {
        DocumentRecord document = new DocumentRecord("file" + id + ".pdf", "/tmp/file" + id + ".pdf", DocumentRecordStatus.PENDING);
        document.setId(id);
        return document;
    }

    @Test
    @DisplayName("Should do nothing when no PENDING documents are found")
    void pollAndDispatch_noPendingDocuments_doesNothing() {
        // Arrange
        documentPollerService = pollerWithBatchSize(BATCH_SIZE);
        when(documentRecordRepository.findPendingDocumentsForProcessing(BATCH_SIZE)).thenReturn(List.of());

        // Act
        documentPollerService.pollAndDispatch();

        // Assert
        verifyNoInteractions(documentWorkerService);
    }

    @Test
    @DisplayName("Should dispatch every fetched PENDING document to the worker")
    void pollAndDispatch_pendingDocumentsFound_dispatchesEachToWorker() {
        // Arrange
        documentPollerService = pollerWithBatchSize(BATCH_SIZE);
        List<DocumentRecord> pendingDocuments = List.of(pendingDocument(1L), pendingDocument(2L), pendingDocument(3L));
        when(documentRecordRepository.findPendingDocumentsForProcessing(BATCH_SIZE)).thenReturn(pendingDocuments);

        // Act
        documentPollerService.pollAndDispatch();

        // Assert
        verify(documentWorkerService).process(1L);
        verify(documentWorkerService).process(2L);
        verify(documentWorkerService).process(3L);
    }

    @Test
    @DisplayName("Should continue dispatching remaining documents when one dispatch throws")
    void pollAndDispatch_singleDispatchThrows_continuesWithRemainingDocuments() {
        // Arrange
        documentPollerService = pollerWithBatchSize(BATCH_SIZE);
        List<DocumentRecord> pendingDocuments = List.of(pendingDocument(1L), pendingDocument(2L), pendingDocument(3L));
        when(documentRecordRepository.findPendingDocumentsForProcessing(BATCH_SIZE)).thenReturn(pendingDocuments);
        doThrow(new RuntimeException("dispatch failed")).when(documentWorkerService).process(2L);

        // Act
        documentPollerService.pollAndDispatch();

        // Assert
        verify(documentWorkerService).process(1L);
        verify(documentWorkerService).process(2L);
        verify(documentWorkerService).process(3L);
    }

    @Test
    @DisplayName("Should not propagate exceptions raised while fetching PENDING documents")
    void pollAndDispatch_repositoryThrows_doesNotPropagate() {
        // Arrange
        documentPollerService = pollerWithBatchSize(BATCH_SIZE);
        when(documentRecordRepository.findPendingDocumentsForProcessing(BATCH_SIZE))
                .thenThrow(new RuntimeException("database unavailable"));

        // Act & Assert
        assertThatCode(() -> documentPollerService.pollAndDispatch()).doesNotThrowAnyException();
        verifyNoInteractions(documentWorkerService);
    }

    @Test
    @DisplayName("Should fetch documents using the configured batch size")
    void pollAndDispatch_passesConfiguredBatchSizeToRepository() {
        // Arrange
        int customBatchSize = 7;
        documentPollerService = pollerWithBatchSize(customBatchSize);
        when(documentRecordRepository.findPendingDocumentsForProcessing(customBatchSize)).thenReturn(List.of());

        // Act
        documentPollerService.pollAndDispatch();

        // Assert
        verify(documentRecordRepository).findPendingDocumentsForProcessing(customBatchSize);
    }

    @Test
    @DisplayName("Should do nothing when document upload feature flag is disabled")
    void pollAndDispatch_featureFlagDisabled_doesNothing() {

        featureFlags.setDocumentUploadEnabled(false);
        documentPollerService = pollerWithBatchSize(BATCH_SIZE);

        documentPollerService.pollAndDispatch();

        verifyNoInteractions(documentRecordRepository, documentWorkerService);
    }
}
