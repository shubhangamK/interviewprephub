package com.interviewprephub.backend.util;

import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/** Small helper for the JSON-in-TEXT columns used by the AI entities. */
@Component
public class AiJson {

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final JsonMapper mapper;

    public AiJson(JsonMapper jsonMapper) {
        this.mapper = jsonMapper.rebuild().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
    }

    public String write(Object value) {
        if (value == null) {
            return null;
        }
        return mapper.writeValueAsString(value);
    }

    public List<String> readList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> list = mapper.readValue(json, STRING_LIST);
            return list == null ? List.of() : list;
        } catch (JacksonException e) {
            return List.of();
        }
    }

    public <T> T read(String json, Class<T> type) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return mapper.readValue(json, type);
        } catch (JacksonException e) {
            return null;
        }
    }

    /** Clean list: trims, drops blanks/duplicates, caps item count and length. */
    public static List<String> clean(List<String> items, int maxItems, int maxLength) {
        if (items == null) {
            return List.of();
        }
        return items.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .map(s -> s.length() > maxLength ? s.substring(0, maxLength) : s)
                .distinct()
                .limit(maxItems)
                .toList();
    }
}
