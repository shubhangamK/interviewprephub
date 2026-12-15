package com.interviewprephub.backend.ai.core;

import com.interviewprephub.backend.ai.prompt.PromptTemplateService;
import com.interviewprephub.backend.ai.provider.AiException;
import com.interviewprephub.backend.ai.provider.AiProviderRegistry;
import com.interviewprephub.backend.config.ai.AiProperties;
import com.interviewprephub.backend.dto.ai.payload.MockQuestionPayload;
import com.interviewprephub.backend.support.ScriptedAiProvider;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class AiGatewayTest {

    private ScriptedAiProvider provider;
    private AiUsageRecorder usage;
    private AiResponseCacheService cache;
    private AiProperties properties;
    private AiGateway gateway;

    @BeforeEach
    void setUp() {
        provider = new ScriptedAiProvider();
        usage = mock(AiUsageRecorder.class);
        cache = mock(AiResponseCacheService.class);
        when(cache.get(anyString())).thenReturn(Optional.empty());
        properties = new AiProperties();
        properties.setProvider("scripted");
        properties.setRetryBackoff(Duration.ofMillis(1));
        properties.setMaxRetryWait(Duration.ofMillis(5));
        properties.setMaxRetries(2);
        gateway = newGateway();
    }

    private AiGateway newGateway() {
        return new AiGateway(new AiProviderRegistry(List.of(provider), properties), new PromptTemplateService(), usage, cache,
                Validation.buildDefaultValidatorFactory().getValidator(), properties, JsonMapper.builder().build());
    }

    private AiCall<MockQuestionPayload> call(String cacheKey) {
        Map<String, String> vars = new HashMap<>();
        vars.put("role", "SDE");
        vars.put("technology", "Java");
        vars.put("experienceLevel", "MID");
        vars.put("turnNumber", "1");
        vars.put("totalQuestions", "5");
        vars.put("difficulty", "EASY");
        vars.put("history", "(none)");
        return new AiCall<>(AiOperation.MOCK_INTERVIEW_QUESTION, "mock-interview-question", vars,
                MockQuestionPayload.class, "user@test", cacheKey, 0.5);
    }

    @Test
    void parsesValidatesAndLogsSuccess() {
        AiResult<MockQuestionPayload> result = gateway.generate(call(null));
        assertThat(result.value().question()).isEqualTo("Mock question 1 at EASY");
        assertThat(result.cached()).isFalse();
        assertThat(provider.received().get(0).jsonResponse()).isTrue();
        assertThat(provider.received().get(0).systemInstruction()).contains("live technical interview");
        verify(usage).success(eq(AiOperation.MOCK_INTERVIEW_QUESTION), eq("user@test"), anyString(), any(), anyLong());
    }

    @Test
    void extractsJsonFromFencesAndProse() {
        assertThat(AiGateway.extractJson("Sure! ```json\n{\"a\":1}\n``` hope it helps")).isEqualTo("{\"a\":1}");
        assertThat(AiGateway.extractJson("```json\n{\"a\":{\"b\":2}}\n```")).isEqualTo("{\"a\":{\"b\":2}}");
        assertThatThrownBy(() -> AiGateway.extractJson("no json here")).isInstanceOf(AiException.class);
    }

    @Test
    void retriesRetryableFailuresThenSucceeds() {
        provider.enqueueFailure(AiException.Kind.UNAVAILABLE);
        provider.enqueueFailure(AiException.Kind.RATE_LIMITED);
        assertThat(gateway.generate(call(null)).value().question()).startsWith("Mock question");
        assertThat(provider.received()).hasSize(3);
        verify(usage, times(2)).failure(any(), any(), any(), any(), any(), any(), any(), anyLong());
    }

    @Test
    void doesNotRetryNonRetryableFailures() {
        provider.enqueueFailure(AiException.Kind.AUTHENTICATION);
        assertThatThrownBy(() -> gateway.generate(call(null)))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getKind()).isEqualTo(AiException.Kind.AUTHENTICATION));
        assertThat(provider.received()).hasSize(1);
    }

    @Test
    void retriesMalformedOutputOnceThenFails() {
        provider.enqueueRaw("not json");
        provider.enqueueRaw("{\"question\":\"\"}"); // fails bean validation (@NotBlank)
        provider.enqueueRaw("{\"question\":\"never reached\"}");
        assertThatThrownBy(() -> gateway.generate(call(null)))
                .isInstanceOfSatisfying(AiException.class, e -> {
                    assertThat(e.getKind()).isEqualTo(AiException.Kind.INVALID_RESPONSE);
                    assertThat(e.getMessage()).contains("question");
                });
        assertThat(provider.received()).hasSize(2);
    }

    @Test
    void servesCacheHitsWithoutCallingTheProvider() {
        when(cache.get(anyString())).thenReturn(Optional.of("{\"question\":\"cached q\",\"type\":\"CODING\"}"));
        AiResult<MockQuestionPayload> result = gateway.generate(call("same-input"));
        assertThat(result.cached()).isTrue();
        assertThat(result.value().question()).isEqualTo("cached q");
        assertThat(provider.received()).isEmpty();
        verify(usage).cacheHit(AiOperation.MOCK_INTERVIEW_QUESTION, "user@test", "scripted", "scripted-model");
    }

    @Test
    void storesSuccessfulResponsesInCacheWhenKeyed() {
        gateway.generate(call("k"));
        verify(cache).put(anyString(), eq(AiOperation.MOCK_INTERVIEW_QUESTION), contains("Mock question 1"));
    }

    @Test
    void enforcesPerUserRateLimit() {
        properties.getRateLimit().setRequestsPerMinute(2);
        gateway = newGateway();
        gateway.generate(call(null));
        gateway.generate(call(null));
        assertThatThrownBy(() -> gateway.generate(call(null)))
                .isInstanceOfSatisfying(AiException.class, e -> {
                    assertThat(e.getKind()).isEqualTo(AiException.Kind.USER_RATE_LIMITED);
                    assertThat(e.getRetryAfter()).isEqualTo(Duration.ofSeconds(60));
                });
        assertThat(provider.received()).hasSize(2);
    }

    @Test
    void failsFastWhenProviderNotConfigured() {
        provider.setConfigured(false);
        assertThatThrownBy(() -> gateway.generate(call(null)))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getKind()).isEqualTo(AiException.Kind.NOT_CONFIGURED));
        assertThat(provider.received()).isEmpty();
    }

    @Test
    void unknownProviderNameFailsAtStartup() {
        properties.setProvider("does-not-exist");
        assertThatThrownBy(this::newGateway).isInstanceOf(IllegalStateException.class).hasMessageContaining("does-not-exist");
    }
}
