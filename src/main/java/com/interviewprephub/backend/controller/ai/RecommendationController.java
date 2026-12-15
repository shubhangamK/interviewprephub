package com.interviewprephub.backend.controller.ai;

import com.interviewprephub.backend.dto.ai.ApiResponse;
import com.interviewprephub.backend.dto.ai.InsightsDto;
import com.interviewprephub.backend.dto.ai.ProgressDto;
import com.interviewprephub.backend.dto.ai.RoadmapDto;
import com.interviewprephub.backend.dto.ai.RoadmapRequest;
import com.interviewprephub.backend.service.ai.RecommendationService;
import com.interviewprephub.backend.util.CurrentUserProvider;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/recommendations")
public class RecommendationController {

    private final RecommendationService service;
    private final CurrentUserProvider currentUser;

    public RecommendationController(RecommendationService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping("/insights")
    public ApiResponse<InsightsDto> insights() {
        return ApiResponse.ok(service.insights(currentUser.requireUser()));
    }

    @PostMapping("/roadmap")
    public ResponseEntity<ApiResponse<RoadmapDto>> roadmap(@Valid @RequestBody(required = false) RoadmapRequest request) {
        RoadmapRequest effective = request == null ? new RoadmapRequest(null, null, null) : request;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.generateRoadmap(effective, currentUser.requireUser())));
    }

    @GetMapping("/roadmap/latest")
    public ApiResponse<RoadmapDto> latestRoadmap() {
        return ApiResponse.ok(service.latestRoadmap(currentUser.requireUser()));
    }

    @GetMapping("/progress")
    public ApiResponse<ProgressDto> progress(@RequestParam(value = "days", defaultValue = "30") int days) {
        return ApiResponse.ok(service.progress(currentUser.requireUser(), Math.min(365, Math.max(7, days))));
    }
}
