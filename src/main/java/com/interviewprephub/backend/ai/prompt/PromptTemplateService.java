package com.interviewprephub.backend.ai.prompt;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads prompt templates from {@code classpath:prompts/<name>.txt}. A template has a
 * {@code ### SYSTEM} section and a {@code ### USER} section and uses {@code {{variable}}}
 * placeholders. Keeping prompts as resources keeps them out of business logic and
 * reviewable on their own.
 */
@Component
public class PromptTemplateService {

    public record RenderedPrompt(String system, String user) {
    }

    private record Template(String system, String user) {
    }

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([a-zA-Z0-9_]+)}}");
    private static final String SYSTEM_MARKER = "### SYSTEM";
    private static final String USER_MARKER = "### USER";

    private final Map<String, Template> cache = new ConcurrentHashMap<>();

    public RenderedPrompt render(String name, Map<String, String> variables) {
        Template template = cache.computeIfAbsent(name, this::load);
        return new RenderedPrompt(fill(name, template.system(), variables), fill(name, template.user(), variables));
    }

    private Template load(String name) {
        if (!name.matches("[a-z0-9-]+")) {
            throw new IllegalArgumentException("Invalid prompt template name");
        }
        ClassPathResource resource = new ClassPathResource("prompts/" + name + ".txt");
        try (InputStream in = resource.getInputStream()) {
            String content = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            int systemIdx = content.indexOf(SYSTEM_MARKER);
            int userIdx = content.indexOf(USER_MARKER);
            if (systemIdx < 0 || userIdx < 0 || userIdx < systemIdx) {
                throw new IllegalStateException("Prompt template '" + name + "' must contain SYSTEM then USER sections");
            }
            String system = content.substring(systemIdx + SYSTEM_MARKER.length(), userIdx).trim();
            String user = content.substring(userIdx + USER_MARKER.length()).trim();
            return new Template(system, user);
        } catch (IOException e) {
            throw new IllegalStateException("Prompt template '" + name + "' not found", e);
        }
    }

    private String fill(String name, String text, Map<String, String> variables) {
        Matcher matcher = PLACEHOLDER.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            if (!variables.containsKey(key)) {
                throw new IllegalStateException("Prompt template '" + name + "' is missing variable '" + key + "'");
            }
            String value = variables.get(key);
            matcher.appendReplacement(out, Matcher.quoteReplacement(value == null ? "" : value));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
