package de.ipb_halle.server.tests;

import de.ipb_halle.server.services.client.DownstreamConsumerClient;
import de.ipb_halle.server.services.client.dto.ExtractionResult;
import de.ipb_halle.server.services.exceptions.DownstreamConsumptionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.ResourceAccessException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@DisplayName("DownstreamConsumerClient Unit Tests")
class DownstreamConsumerClientTest {

    private MockRestServiceServer mockServer;
    private DownstreamConsumerClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://fastapi-app:8000");
        mockServer = MockRestServiceServer.bindTo(builder).build();
        client = new DownstreamConsumerClient(builder.build());
    }

    @Test
    @DisplayName("Should return the parsed ExtractionResult on a successful response")
    void consume_successfulResponse_returnsExtractionResult() throws Exception {
        // Arrange
        Path file = Files.createTempFile("downstream-client-test", ".pdf");
        Files.writeString(file, "pdf-bytes");
        String expectedBase64 = Base64.getEncoder().encodeToString(Files.readAllBytes(file));
        String responseBody = """
                {"compounds":[{"id":"c1","name":"Caffeine","smiles":"CN1C=NC2=C1C(=O)N(C(=O)N2C)C"}]}
                """;

        mockServer.expect(requestTo("http://fastapi-app:8000/api/v1/extract"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.file_name").value("test.pdf"))
                .andExpect(jsonPath("$.file").value(expectedBase64))
                .andRespond(withSuccess(responseBody, MediaType.APPLICATION_JSON));

        try {
            // Act
            ExtractionResult result = client.consume(file.toString(), "test.pdf");

            // Assert
            assertThat(result.getCompounds()).hasSize(1);
            assertThat(result.getCompounds().get(0).getName()).isEqualTo("Caffeine");
            mockServer.verify();
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    @DisplayName("Should wrap a file read failure as ResourceAccessException without calling downstream")
    void consume_fileDoesNotExist_wrapsIOExceptionAsResourceAccessException() {
        // Arrange
        String missingFilePath = "/tmp/does-not-exist-" + System.nanoTime() + ".pdf";

        // Act & Assert
        assertThatThrownBy(() -> client.consume(missingFilePath, "missing.pdf"))
                .isInstanceOf(ResourceAccessException.class);
        mockServer.verify(); // no HTTP interactions expected/recorded
    }

    @Test
    @DisplayName("Should wrap the triggering exception in a DownstreamConsumptionException when recover is invoked")
    void recover_invokedDirectly_throwsDownstreamConsumptionExceptionWithCause() {
        // Arrange
        ResourceAccessException cause = new ResourceAccessException("connection refused");

        // Act & Assert
        assertThatThrownBy(() -> client.recover(cause, "/tmp/file.pdf", "file.pdf"))
                .isInstanceOf(DownstreamConsumptionException.class)
                .hasMessageContaining("file.pdf")
                .hasMessageContaining("/tmp/file.pdf")
                .hasCause(cause);
    }
}
