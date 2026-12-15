package com.interviewprephub.backend.ai.provider;

import com.interviewprephub.backend.config.ai.AiConfig;
import com.interviewprephub.backend.config.ai.AiProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Exercises the real HTTP client code against a local stub of the Gemini REST API. */
class GeminiAiProviderTest {

    private HttpServer server;
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicReference<String> requestKeyHeader = new AtomicReference<>();
    private final AtomicReference<String> requestQuery = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String responseBody = "{}";
    private volatile String retryAfter;
    private volatile long delayMs;
    private final JsonMapper mapper = JsonMapper.builder().build();
    private GeminiAiProvider provider;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            requestKeyHeader.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            requestQuery.set(exchange.getRequestURI().toString());
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            if (retryAfter != null) {
                exchange.getResponseHeaders().add("Retry-After", retryAfter);
            }
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            } catch (IOException ignored) {
                // client timed out
            }
        });
        server.start();

        AiProperties props = new AiProperties();
        props.setReadTimeout(Duration.ofMillis(500));
        props.getGemini().setApiKey("secret-key-123");
        props.getGemini().setModel("gemini-2.5-flash");
        props.getGemini().setThinkingBudget(0);
        props.getGemini().setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta");
        provider = new GeminiAiProvider(new AiConfig().aiRestClient(props), props, mapper);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static final String OK = """
            {"candidates":[{"content":{"parts":[{"text":"thinking...","thought":true},{"text":"{\\"a\\":1}"}]},
              "finishReason":"STOP"}],
             "usageMetadata":{"promptTokenCount":120,"candidatesTokenCount":30,"thoughtsTokenCount":20},
             "modelVersion":"gemini-2.5-flash-001"}
            """;

    @Test
    void sendsKeyInHeaderAndParsesTextAndUsage() {
        responseBody = OK;
        AiCompletion completion = provider.complete(new AiPrompt("sys", "user msg", true, 0.3, 1024));

        assertThat(completion.text()).isEqualTo("{\"a\":1}");
        assertThat(completion.inputTokens()).isEqualTo(120);
        assertThat(completion.outputTokens()).isEqualTo(50); // candidates + thoughts are billed as output
        assertThat(completion.model()).isEqualTo("gemini-2.5-flash-001");
        assertThat(requestKeyHeader.get()).isEqualTo("secret-key-123");
        assertThat(requestQuery.get()).isEqualTo("/v1beta/models/gemini-2.5-flash:generateContent").doesNotContain("key=");

        JsonNode body = mapper.readTree(requestBody.get());
        assertThat(body.path("systemInstruction").path("parts").get(0).path("text").asString()).isEqualTo("sys");
        assertThat(body.path("generationConfig").path("responseMimeType").asString()).isEqualTo("application/json");
        assertThat(body.path("generationConfig").path("thinkingConfig").path("thinkingBudget").asInt()).isZero();
    }

    @Test
    void mapsRateLimitWithRetryAfter() {
        status = 429;
        retryAfter = "7";
        responseBody = "{\"error\":{\"message\":\"Resource exhausted\"}}";
        assertThatThrownBy(() -> provider.complete(new AiPrompt(null, "x", true, 0, 10)))
                .isInstanceOfSatisfying(AiException.class, e -> {
                    assertThat(e.getKind()).isEqualTo(AiException.Kind.RATE_LIMITED);
                    assertThat(e.getRetryAfter()).isEqualTo(Duration.ofSeconds(7));
                    assertThat(e.isRetryable()).isTrue();
                });
    }

    @Test
    void mapsInvalidKeyAndServerErrorsWithoutLeakingTheKey() {
        status = 400;
        responseBody = "{\"error\":{\"message\":\"API key not valid. Please pass a valid API key.\"}}";
        assertThatThrownBy(() -> provider.complete(new AiPrompt(null, "x", true, 0, 10)))
                .isInstanceOfSatisfying(AiException.class, e -> {
                    assertThat(e.getKind()).isEqualTo(AiException.Kind.AUTHENTICATION);
                    assertThat(e.getMessage()).doesNotContain("secret-key-123");
                });
        status = 503;
        responseBody = "{\"error\":{\"message\":\"overloaded\"}}";
        assertThatThrownBy(() -> provider.complete(new AiPrompt(null, "x", true, 0, 10)))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getKind()).isEqualTo(AiException.Kind.UNAVAILABLE));
    }

    @Test
    void mapsSafetyBlocksAndTruncation() {
        responseBody = "{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}";
        assertThatThrownBy(() -> provider.complete(new AiPrompt(null, "x", true, 0, 10)))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getKind()).isEqualTo(AiException.Kind.CONTENT_BLOCKED));
        responseBody = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"a\\\":\"}]},\"finishReason\":\"MAX_TOKENS\"}]}";
        assertThatThrownBy(() -> provider.complete(new AiPrompt(null, "x", true, 0, 10)))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getKind()).isEqualTo(AiException.Kind.INVALID_RESPONSE));
    }

    @Test
    void timesOutAsUnavailable() {
        responseBody = OK;
        delayMs = 1500;
        assertThatThrownBy(() -> provider.complete(new AiPrompt(null, "x", true, 0, 10)))
                .isInstanceOfSatisfying(AiException.class, e -> {
                    assertThat(e.getKind()).isEqualTo(AiException.Kind.UNAVAILABLE);
                    assertThat(e.getMessage()).doesNotContain("127.0.0.1");
                });
    }

    @Test
    void unconfiguredProviderFailsFast() {
        AiProperties props = new AiProperties();
        props.getGemini().setApiKey("YOUR_ACTUAL_API_KEY");
        GeminiAiProvider unconfigured = new GeminiAiProvider(new AiConfig().aiRestClient(props), props, mapper);
        assertThat(unconfigured.isConfigured()).isFalse();
        assertThatThrownBy(() -> unconfigured.complete(new AiPrompt(null, "x", true, 0, 10)))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getKind()).isEqualTo(AiException.Kind.NOT_CONFIGURED));
    }
}
