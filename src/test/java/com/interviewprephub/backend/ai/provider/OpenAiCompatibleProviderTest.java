package com.interviewprephub.backend.ai.provider;

import com.interviewprephub.backend.config.ai.AiConfig;
import com.interviewprephub.backend.config.ai.AiProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class OpenAiCompatibleProviderTest {

    @Test
    void sendsChatCompletionAndParsesUsage() throws Exception {
        AtomicReference<String> auth = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", ex -> {
            auth.set(ex.getRequestHeaders().getFirst("Authorization"));
            body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = """
                    {"model":"gpt-4o-mini-2024","choices":[{"message":{"content":"{\\"ok\\":true}"},"finish_reason":"stop"}],
                     "usage":{"prompt_tokens":11,"completion_tokens":7}}""".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, out.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(out);
            }
        });
        server.start();
        try {
            AiProperties props = new AiProperties();
            props.getOpenai().setApiKey("sk-test");
            props.getOpenai().setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/");
            JsonMapper mapper = JsonMapper.builder().build();
            OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(new AiConfig().aiRestClient(props), props, mapper);

            AiCompletion c = provider.complete(new AiPrompt("system", "user", true, 0.2, 100));
            assertThat(c.text()).isEqualTo("{\"ok\":true}");
            assertThat(c.inputTokens()).isEqualTo(11);
            assertThat(c.outputTokens()).isEqualTo(7);
            assertThat(auth.get()).isEqualTo("Bearer sk-test");
            JsonNode sent = mapper.readTree(body.get());
            assertThat(sent.path("response_format").path("type").asString()).isEqualTo("json_object");
            assertThat(sent.path("messages").get(0).path("role").asString()).isEqualTo("system");
        } finally {
            server.stop(0);
        }
    }
}
