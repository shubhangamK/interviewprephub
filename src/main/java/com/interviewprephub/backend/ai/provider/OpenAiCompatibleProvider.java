package com.interviewprephub.backend.ai.provider;

import com.interviewprephub.backend.config.ai.AiConfig;
import com.interviewprephub.backend.config.ai.AiProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI Chat Completions implementation. Works with any OpenAI-compatible endpoint
 * (OpenAI, Azure-compatible gateways, OpenRouter, local vLLM/Ollama) via {@code ai.openai.base-url}.
 */
@Component
public class OpenAiCompatibleProvider implements AiProvider {

    static final String NAME = "openai";

    private final RestClient restClient;
    private final AiProperties.Provider config;
    private final JsonMapper jsonMapper;

    public OpenAiCompatibleProvider(@Qualifier(AiConfig.AI_REST_CLIENT) RestClient restClient,
                                    AiProperties properties,
                                    JsonMapper jsonMapper) {
        this.restClient = restClient;
        this.config = properties.getOpenai();
        this.jsonMapper = jsonMapper;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String model() {
        return StringUtils.hasText(config.getModel()) ? config.getModel() : "gpt-4o-mini";
    }

    @Override
    public boolean isConfigured() {
        return StringUtils.hasText(config.getApiKey());
    }

    @Override
    public AiCompletion complete(AiPrompt prompt) {
        if (!isConfigured()) {
            throw new AiException(AiException.Kind.NOT_CONFIGURED,
                    "OpenAI API key is not configured (set OPENAI_API_KEY)");
        }
        List<Map<String, Object>> messages = new ArrayList<>();
        if (StringUtils.hasText(prompt.systemInstruction())) {
            messages.add(Map.of("role", "system", "content", prompt.systemInstruction()));
        }
        messages.add(Map.of("role", "user", "content", prompt.userMessage()));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model());
        body.put("messages", messages);
        body.put("temperature", prompt.temperature());
        body.put("max_tokens", prompt.maxOutputTokens());
        if (prompt.jsonResponse()) {
            body.put("response_format", Map.of("type", "json_object"));
        }

        String baseUrl = StringUtils.hasText(config.getBaseUrl()) ? config.getBaseUrl() : "https://api.openai.com/v1";
        HttpAiSupport.RawResponse response = HttpAiSupport.post(restClient,
                baseUrl.replaceAll("/+$", "") + "/chat/completions",
                h -> h.set(HttpHeaders.AUTHORIZATION, "Bearer " + config.getApiKey()),
                jsonMapper.writeValueAsString(body));

        JsonNode root = readTree(response.body());
        if (response.status() >= 400) {
            String message = root == null ? null : root.path("error").path("message").asString(null);
            throw HttpAiSupport.mapErrorStatus("OpenAI", response, message);
        }
        if (root == null) {
            throw new AiException(AiException.Kind.INVALID_RESPONSE, "OpenAI returned an unreadable response");
        }
        JsonNode choice = root.path("choices").path(0);
        String finishReason = choice.path("finish_reason").asString("");
        if ("content_filter".equals(finishReason)) {
            throw new AiException(AiException.Kind.CONTENT_BLOCKED,
                    "The AI provider declined to process this content");
        }
        if ("length".equals(finishReason)) {
            throw new AiException(AiException.Kind.INVALID_RESPONSE,
                    "The AI response was truncated; try a smaller request");
        }
        String text = choice.path("message").path("content").asString("");
        if (text.isBlank()) {
            throw new AiException(AiException.Kind.INVALID_RESPONSE, "OpenAI returned an empty response");
        }
        JsonNode usage = root.path("usage");
        return new AiCompletion(text, NAME, root.path("model").asString(model()),
                usage.path("prompt_tokens").asInt(0), usage.path("completion_tokens").asInt(0), finishReason);
    }

    private JsonNode readTree(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            return jsonMapper.readTree(body);
        } catch (JacksonException e) {
            return null;
        }
    }
}
