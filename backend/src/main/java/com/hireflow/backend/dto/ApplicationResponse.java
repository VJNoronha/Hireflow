package com.hireflow.backend.dto;

import com.hireflow.backend.domain.ApplicationStatus;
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
public class ApplicationResponse {
    private UUID id;
    private UUID jobId;
    private String jobTitle;
    private UUID candidateId;
    private String candidateName;
    private ApplicationStatus status;
    private Double aiMatchScore;
    private String aiFeedback;
    private LocalDateTime createdAt;
}
