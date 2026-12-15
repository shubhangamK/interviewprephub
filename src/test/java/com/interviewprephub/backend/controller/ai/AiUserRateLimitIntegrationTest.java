package com.interviewprephub.backend.controller.ai;

import com.interviewprephub.backend.entity.User;
import com.interviewprephub.backend.repository.UserRepository;
import com.interviewprephub.backend.support.ScriptedAiConfig;
import com.interviewprephub.backend.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(ScriptedAiConfig.class)
@TestPropertySource(properties = {"ai.provider=scripted", "ai.rate-limit.requests-per-minute=2"})
class AiUserRateLimitIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired JwtUtil jwt;

    @Test
    void limitsAiRequestsPerUser() throws Exception {
        User u = users.save(User.builder().email("rl-" + UUID.randomUUID() + "@test.dev").password("x").fullName("R")
                .isActive(true).isVerified(true).build());
        String token = "Bearer " + jwt.generateToken(u);
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/ai/evaluations").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"question\":\"Q" + i + "?\",\"answer\":\"an answer\"}"))
                    .andExpect(status().isCreated());
        }
        mvc.perform(post("/api/ai/evaluations").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Q3?\",\"answer\":\"an answer\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }
}
