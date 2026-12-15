package com.interviewprephub.backend.controller.ai;

import com.interviewprephub.backend.dto.ai.ApiResponse;
import com.interviewprephub.backend.dto.ai.UsageDto;
import com.interviewprephub.backend.service.ai.AiUsageService;
import com.interviewprephub.backend.util.CurrentUserProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai/usage")
public class AiUsageController {

    private final AiUsageService service;
    private final CurrentUserProvider currentUser;

    public AiUsageController(AiUsageService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** Token usage, estimated cost, latency and failure counts of the current user's AI requests. */
    @GetMapping
    public ApiResponse<UsageDto> usage(@RequestParam(value = "days", defaultValue = "30") int days) {
        return ApiResponse.ok(service.usage(currentUser.requireUser(), Math.min(365, Math.max(1, days))));
    }
}
