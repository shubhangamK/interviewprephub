package com.interviewprephub.backend.ai.core;

import com.interviewprephub.backend.config.ai.AiProperties;
import com.interviewprephub.backend.repository.AiRequestLogRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class AiUsageRecorderTest {

    @Test
    void estimatesCostFromPerMillionPricingIncludingVersionedModels() {
        AiProperties props = new AiProperties();
        AiProperties.Price flash = new AiProperties.Price();
        flash.setInputPerMillion(new BigDecimal("0.30"));
        flash.setOutputPerMillion(new BigDecimal("2.50"));
        props.getPricing().put("gemini-2.5-flash", flash);
        AiUsageRecorder recorder = new AiUsageRecorder(mock(AiRequestLogRepository.class), props);

        assertThat(recorder.estimateCost("gemini-2.5-flash", 1_000_000, 0)).isEqualByComparingTo("0.30");
        assertThat(recorder.estimateCost("gemini-2.5-flash-001", 2000, 1000)).isEqualByComparingTo("0.003100");
        assertThat(recorder.estimateCost("unknown-model", 1000, 1000)).isEqualByComparingTo("0");
    }
}
