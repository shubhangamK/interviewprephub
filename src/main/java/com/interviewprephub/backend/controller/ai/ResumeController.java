package com.interviewprephub.backend.controller.ai;

import com.interviewprephub.backend.dto.ai.ApiResponse;
import com.interviewprephub.backend.dto.ai.GenerateQuestionsResponse;
import com.interviewprephub.backend.dto.ai.ResumeDto;
import com.interviewprephub.backend.dto.ai.ResumeQuestionsRequest;
import com.interviewprephub.backend.service.ai.ResumeService;
import com.interviewprephub.backend.util.CurrentUserProvider;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/ai/resumes")
public class ResumeController {

    private final ResumeService service;
    private final CurrentUserProvider currentUser;

    public ResumeController(ResumeService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ResumeDto>> upload(@RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.upload(file, currentUser.requireUser())));
    }

    @GetMapping
    public ApiResponse<List<ResumeDto>> list() {
        return ApiResponse.ok(service.list(currentUser.requireUser()));
    }

    @GetMapping("/{id}")
    public ApiResponse<ResumeDto> get(@PathVariable("id") Long id) {
        return ApiResponse.ok(service.get(id, currentUser.requireUser()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        service.delete(id, currentUser.requireUser());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/questions")
    public ResponseEntity<ApiResponse<GenerateQuestionsResponse>> questions(@PathVariable("id") Long id,
                                                                            @Valid @RequestBody ResumeQuestionsRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.generateQuestions(id, request, currentUser.requireUser())));
    }
}
