package com.interviewprephub.backend.ai.provider;

import com.interviewprephub.backend.config.ai.AiConfig;
import com.interviewprephub.backend.config.ai.AiProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Google Gemini (Generative Language API) implementation. The key is sent in the
 * {@code x-goog-api-key} header rather than the query string so it can never leak
 * into logs or exception messages.
 */
@Component
public class GeminiAiProvider implements AiProvider {

    static final String NAME = "gemini";

    private static final Set<String> BLOCKED_REASONS =
            Set.of("SAFETY", "RECITATION", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII");

    private static final List<Map<String, Object>> SAFETY_SETTINGS = List.of(
            Map.of("category", "HARM_CATEGORY_HARASSMENT", "threshold", "BLOCK_MEDIUM_AND_ABOVE"),
            Map.of("category", "HARM_CATEGORY_HATE_SPEECH", "threshold", "BLOCK_MEDIUM_AND_ABOVE"),
            Map.of("category", "HARM_CATEGORY_SEXUALLY_EXPLICIT", "threshold", "BLOCK_MEDIUM_AND_ABOVE"),
            Map.of("category", "HARM_CATEGORY_DANGEROUS_CONTENT", "threshold", "BLOCK_MEDIUM_AND_ABOVE"));

    private final RestClient restClient;
    private final AiProperties.Provider config;
    private final JsonMapper jsonMapper;

    public GeminiAiProvider(@Qualifier(AiConfig.AI_REST_CLIENT) RestClient restClient,
                            AiProperties properties,
                            JsonMapper jsonMapper) {
        this.restClient = restClient;
        this.config = properties.getGemini();
        this.jsonMapper = jsonMapper;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String model() {
        return StringUtils.hasText(config.getModel()) ? config.getModel() : "gemini-2.5-flash";
    }

    @Override
    public boolean isConfigured() {
        String key = config.getApiKey();
        return StringUtils.hasText(key) && !key.startsWith("YOUR_");
    }

    @Override
    public AiCompletion complete(AiPrompt prompt) {
        if (!isConfigured()) {
            throw new AiException(AiException.Kind.NOT_CONFIGURED,
                    "Gemini API key is not configured (set GEMINI_API_KEY)");
        }

        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("temperature", prompt.temperature());
        generationConfig.put("maxOutputTokens", prompt.maxOutputTokens());
        if (prompt.jsonResponse()) {
            generationConfig.put("responseMimeType", "application/json");
        }
        if (config.getThinkingBudget() >= 0) {
            generationConfig.put("thinkingConfig", Map.of("thinkingBudget", config.getThinkingBudget()));
        }

        Map<String, Object> body = new LinkedHashMap<>();
        if (StringUtils.hasText(prompt.systemInstruction())) {
            body.put("systemInstruction", Map.of("parts", List.of(HttpAiSupport.textPart(prompt.systemInstruction()))));
        }
        body.put("contents", List.of(Map.of(
                "role", "user",
                "parts", List.of(HttpAiSupport.textPart(prompt.userMessage())))));
        body.put("generationConfig", generationConfig);
        body.put("safetySettings", SAFETY_SETTINGS);

        String baseUrl = StringUtils.hasText(config.getBaseUrl())
                ? config.getBaseUrl() : "https://generativelanguage.googleapis.com/v1beta";
        String uri = baseUrl.replaceAll("/+$", "") + "/models/" + model() + ":generateContent";

        HttpAiSupport.RawResponse response = HttpAiSupport.post(restClient, uri,
                h -> h.set("x-goog-api-key", config.getApiKey()), jsonMapper.writeValueAsString(body));

        JsonNode root = readTree(response.body());
        if (response.status() >= 400) {
            String message = root == null ? null : root.path("error").path("message").asString(null);
            throw HttpAiSupport.mapErrorStatus("Gemini", response, message);
        }
        if (root == null) {
            throw new AiException(AiException.Kind.INVALID_RESPONSE, "Gemini returned an unreadable response");
        }
        return parse(root);
    }

    private AiCompletion parse(JsonNode root) {
        JsonNode candidates = root.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            String reason = root.path("promptFeedback").path("blockReason").asString("UNKNOWN");
            throw new AiException(AiException.Kind.CONTENT_BLOCKED,
                    "The AI provider declined to process this content (" + reason + ")");
        }
        JsonNode candidate = candidates.get(0);
        String finishReason = candidate.path("finishReason").asString("");
        if (BLOCKED_REASONS.contains(finishReason)) {
            throw new AiException(AiException.Kind.CONTENT_BLOCKED,
                    "The AI provider declined to process this content (" + finishReason + ")");
        }

        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (part.path("thought").asBoolean(false)) {
                continue;
            }
            text.append(part.path("text").asString(""));
        }
        if ("MAX_TOKENS".equals(finishReason)) {
            throw new AiException(AiException.Kind.INVALID_RESPONSE,
                    "The AI response was truncated; try a smaller request");
        }
        if (text.isEmpty()) {
            throw new AiException(AiException.Kind.INVALID_RESPONSE, "Gemini returned an empty response");
        }

        JsonNode usage = root.path("usageMetadata");
        int input = usage.path("promptTokenCount").asInt(0);
        int output = usage.path("candidatesTokenCount").asInt(0) + usage.path("thoughtsTokenCount").asInt(0);
        String modelVersion = root.path("modelVersion").asString(model());
        return new AiCompletion(text.toString(), NAME, modelVersion, input, output, finishReason);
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
