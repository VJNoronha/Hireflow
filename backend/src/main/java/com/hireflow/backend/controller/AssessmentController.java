package com.hireflow.backend.controller;

import com.hireflow.backend.dto.*;
import com.hireflow.backend.service.AssessmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/assessments")
public class AssessmentController {

    private final AssessmentService assessmentService;

    public AssessmentController(AssessmentService assessmentService) {
        this.assessmentService = assessmentService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('RECRUITER', 'ADMIN')")
    public ResponseEntity<AssessmentResponse> createAssessment(@Valid @RequestBody AssessmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(assessmentService.createAssessment(request));
    }

    @PostMapping("/{id}/questions")
    @PreAuthorize("hasAnyRole('RECRUITER', 'ADMIN')")
    public ResponseEntity<QuestionResponse> addQuestion(
            @PathVariable UUID id,
            @Valid @RequestBody QuestionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(assessmentService.addQuestionToAssessment(id, request));
    }

    @GetMapping("/job/{jobId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AssessmentResponse> getAssessmentByJob(@PathVariable UUID jobId) {
        return ResponseEntity.ok(assessmentService.getAssessmentByJobId(jobId));
    }

    @PostMapping("/submit")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ResponseEntity<SubmissionResponse> submitCode(@Valid @RequestBody AssessmentSubmissionRequest request) {
        return ResponseEntity.ok(assessmentService.submitAssessmentCode(request));
    }
}
