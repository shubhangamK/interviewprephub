package com.interviewprephub.backend.controller.ai;

import com.interviewprephub.backend.dto.ai.ApiResponse;
import com.interviewprephub.backend.dto.ai.EvaluateAnswerRequest;
import com.interviewprephub.backend.dto.ai.EvaluationDto;
import com.interviewprephub.backend.dto.ai.PageResponse;
import com.interviewprephub.backend.service.ai.AnswerEvaluationService;
import com.interviewprephub.backend.util.CurrentUserProvider;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/evaluations")
public class AiEvaluationController {

    private final AnswerEvaluationService service;
    private final CurrentUserProvider currentUser;

    public AiEvaluationController(AnswerEvaluationService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<EvaluationDto>> evaluate(@Valid @RequestBody EvaluateAnswerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.evaluate(request, currentUser.requireUser())));
    }

    @GetMapping
    public ApiResponse<PageResponse<EvaluationDto>> list(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        return ApiResponse.ok(service.list(currentUser.requireUser(), Paging.page(page), Paging.size(size)));
    }

    @GetMapping("/{id}")
    public ApiResponse<EvaluationDto> get(@PathVariable("id") Long id) {
        return ApiResponse.ok(service.get(id, currentUser.requireUser()));
    }
}
