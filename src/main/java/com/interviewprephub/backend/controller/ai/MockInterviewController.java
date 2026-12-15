package com.interviewprephub.backend.controller.ai;

import com.interviewprephub.backend.dto.ai.*;
import com.interviewprephub.backend.service.ai.MockInterviewService;
import com.interviewprephub.backend.util.CurrentUserProvider;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/mock-interviews")
public class MockInterviewController {

    private final MockInterviewService service;
    private final CurrentUserProvider currentUser;

    public MockInterviewController(MockInterviewService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<MockSessionDto>> start(@Valid @RequestBody StartMockInterviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.start(request, currentUser.requireUser())));
    }

    @PostMapping("/{id}/answers")
    public ApiResponse<MockAnswerResponse> answer(@PathVariable("id") Long id,
                                                  @Valid @RequestBody SubmitMockAnswerRequest request) {
        return ApiResponse.ok(service.submitAnswer(id, request, currentUser.requireUser()));
    }

    /** Retries generation of the next question if it failed after an answer was saved. */
    @PostMapping("/{id}/next-question")
    public ApiResponse<MockSessionDto> nextQuestion(@PathVariable("id") Long id) {
        return ApiResponse.ok(service.nextQuestion(id, currentUser.requireUser()));
    }

    /** Ends the interview (early or after the last answer) and returns the final report. */
    @PostMapping("/{id}/complete")
    public ApiResponse<MockSessionDto> complete(@PathVariable("id") Long id) {
        return ApiResponse.ok(service.complete(id, currentUser.requireUser()));
    }

    @GetMapping("/{id}")
    public ApiResponse<MockSessionDto> get(@PathVariable("id") Long id) {
        return ApiResponse.ok(service.get(id, currentUser.requireUser()));
    }

    @GetMapping
    public ApiResponse<PageResponse<MockSessionDto>> list(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        return ApiResponse.ok(service.list(currentUser.requireUser(), Paging.page(page), Paging.size(size)));
    }
}
