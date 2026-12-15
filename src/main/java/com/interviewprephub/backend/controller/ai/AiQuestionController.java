package com.interviewprephub.backend.controller.ai;

import com.interviewprephub.backend.ai.core.AiGateway;
import com.interviewprephub.backend.dto.ai.ApiResponse;
import com.interviewprephub.backend.dto.ai.GenerateQuestionsRequest;
import com.interviewprephub.backend.dto.ai.GenerateQuestionsResponse;
import com.interviewprephub.backend.dto.ai.GeneratedQuestionDto;
import com.interviewprephub.backend.dto.ai.PageResponse;
import com.interviewprephub.backend.entity.enums.QuestionSource;
import com.interviewprephub.backend.service.ai.QuestionGenerationService;
import com.interviewprephub.backend.util.CurrentUserProvider;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
public class AiQuestionController {

    private final QuestionGenerationService service;
    private final CurrentUserProvider currentUser;
    private final AiGateway gateway;

    public AiQuestionController(QuestionGenerationService service, CurrentUserProvider currentUser, AiGateway gateway) {
        this.service = service;
        this.currentUser = currentUser;
        this.gateway = gateway;
    }

    /** Whether AI is available, and which provider/model is active (no secrets). */
    @GetMapping("/status")
    public ApiResponse<AiGateway.ProviderStatus> status() {
        return ApiResponse.ok(gateway.status());
    }

    @PostMapping("/questions/generate")
    public ResponseEntity<ApiResponse<GenerateQuestionsResponse>> generate(@Valid @RequestBody GenerateQuestionsRequest request) {
        GenerateQuestionsResponse response = service.generate(request, currentUser.requireUser());
        String message = response.duplicatesSkipped() > 0
                ? response.duplicatesSkipped() + " duplicate question(s) were skipped" : null;
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response, message));
    }

    @GetMapping("/questions")
    public ApiResponse<PageResponse<GeneratedQuestionDto>> list(
            @RequestParam(value = "technology", required = false) String technology,
            @RequestParam(value = "source", required = false) QuestionSource source,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        return ApiResponse.ok(service.list(currentUser.requireUser(), technology, source,
                Paging.page(page), Paging.size(size)));
    }

    @GetMapping("/questions/{id}")
    public ApiResponse<GeneratedQuestionDto> get(@PathVariable("id") Long id) {
        return ApiResponse.ok(service.get(id, currentUser.requireUser()));
    }
}
