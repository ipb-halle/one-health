package de.ipb_halle.server.tests;

import de.ipb_halle.server.api.DocumentUploadController;
import de.ipb_halle.server.config.FeatureFlags;
import de.ipb_halle.server.data.dtos.DocumentUploadResponseDTO;
import de.ipb_halle.server.services.DocumentUploadService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
@DisplayName("DocumentUploadController Unit Tests")
class DocumentUploadControllerTest {

    @Mock
    private DocumentUploadService documentUploadService;

    @Spy
    private FeatureFlags featureFlags = new FeatureFlags();

    @InjectMocks
    private DocumentUploadController documentUploadController;

    @BeforeEach
    void setUp() {
        featureFlags.setDocumentUploadEnabled(true);
    }

    @Test
    @DisplayName("Should return 413 Payload Too Large when the upload exceeds the configured size limit")
    void handleMaxUploadSizeExceeded_returns413WithErrorBody() {
        // Arrange
        MaxUploadSizeExceededException exception = new MaxUploadSizeExceededException(20L * 1024 * 1024);

        // Act
        ResponseEntity<DocumentUploadResponseDTO> response =
                documentUploadController.handleMaxUploadSizeExceeded(exception);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDocumentId()).isNull();
        assertThat(response.getBody().getStatus()).isEqualTo("ERROR");
        assertThat(response.getBody().getMessage()).contains("exceeds the maximum allowed size");
    }
}
