package com.hireflow.backend.dto;

import com.hireflow.backend.domain.SubmissionLanguage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentSubmissionRequest {

    @NotNull(message = "Application ID is required")
    private UUID applicationId;

    @NotNull(message = "Question ID is required")
    private UUID questionId;

    @NotBlank(message = "Submitted code cannot be empty")
    private String submittedCode;

    @NotNull(message = "Programming language is required")
    private SubmissionLanguage language;
}
