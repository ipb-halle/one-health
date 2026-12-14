package de.ipb_halle.server.tests;

import de.ipb_halle.server.services.client.DownstreamConsumerClient;
import de.ipb_halle.server.services.client.dto.ExtractionResult;
import de.ipb_halle.server.services.exceptions.DownstreamConsumptionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.retry.annotation.EnableRetry;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Exercises the real {@code @Retryable}/{@code @Recover} AOP proxy, which a plain
 * Mockito unit test bypasses when invoking {@link DownstreamConsumerClient} directly.
 */
@SpringJUnitConfig
@DisplayName("DownstreamConsumerClient Retry Behavior Tests")
class DownstreamConsumerClientRetryTest {

    @Configuration
    @EnableRetry
    static class RetryTestConfig {

        @Bean
        RestClient.Builder restClientBuilder() {
            return RestClient.builder().baseUrl("http://fastapi-app:8000");
        }

        // Binding must happen before the builder is built, so this bean is an explicit
        // dependency of restClient() to force creation ordering.
        @Bean
        MockRestServiceServer mockRestServiceServer(RestClient.Builder builder) {
            return MockRestServiceServer.bindTo(builder).build();
        }

        @Bean
        RestClient restClient(RestClient.Builder builder, MockRestServiceServer mockRestServiceServer) {
            return builder.build();
        }

        @Bean
        DownstreamConsumerClient downstreamConsumerClient(RestClient restClient) {
            return new DownstreamConsumerClient(restClient);
        }
    }

    @Autowired
    private MockRestServiceServer mockServer;

    @Autowired
    private DownstreamConsumerClient downstreamConsumerClient;

    @TempDir
    private Path tempDir;

    private Path file;

    @BeforeEach
    void setUp() throws IOException {
        mockServer.reset();
        file = tempDir.resolve("retry-test.pdf");
        Files.writeString(file, "pdf-bytes");
    }

    @Test
    @DisplayName("Should retry on transient failures and eventually succeed")
    void consume_transientFailuresThenSuccess_retriesAndEventuallySucceeds() {
        // Arrange: first two attempts fail, third succeeds
        mockServer.expect(requestTo("http://fastapi-app:8000/api/v1/extract"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withServerError());
        mockServer.expect(requestTo("http://fastapi-app:8000/api/v1/extract"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withServerError());
        mockServer.expect(requestTo("http://fastapi-app:8000/api/v1/extract"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"compounds\":[]}", MediaType.APPLICATION_JSON));

        // Act
        ExtractionResult result = downstreamConsumerClient.consume(file.toString(), "retry-test.pdf");

        // Assert
        assertThat(result.getCompounds()).isEmpty();
        mockServer.verify();
    }

    @Test
    @DisplayName("Should invoke @Recover and throw DownstreamConsumptionException once all attempts are exhausted")
    void consume_allAttemptsFail_recoverThrowsDownstreamConsumptionException() {
        // Arrange: all 3 attempts fail
        for (int i = 0; i < 3; i++) {
            mockServer.expect(requestTo("http://fastapi-app:8000/api/v1/extract"))
                    .andExpect(method(org.springframework.http.HttpMethod.POST))
                    .andRespond(withServerError());
        }

        // Act & Assert
        assertThatThrownBy(() -> downstreamConsumerClient.consume(file.toString(), "retry-test.pdf"))
                .isInstanceOf(DownstreamConsumptionException.class);
        mockServer.verify();
    }
}
