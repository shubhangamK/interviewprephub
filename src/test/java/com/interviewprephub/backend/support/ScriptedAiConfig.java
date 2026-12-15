package com.interviewprephub.backend.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@TestConfiguration
public class ScriptedAiConfig {

    @Bean
    public ScriptedAiProvider scriptedAiProvider() {
        return new ScriptedAiProvider();
    }
}
