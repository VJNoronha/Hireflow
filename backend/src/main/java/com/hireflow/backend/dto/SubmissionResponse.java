package com.hireflow.backend.dto;

import com.hireflow.backend.domain.SubmissionLanguage;
import com.hireflow.backend.domain.SubmissionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubmissionResponse {
    private UUID id;
    private UUID applicationId;
    private UUID questionId;
    private String submittedCode;
    private SubmissionLanguage language;
    private SubmissionStatus status;
    private Double score;
    private String compilerOutput;
    private LocalDateTime submittedAt;
}
