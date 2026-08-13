package com.hireflow.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssessmentResponse {
    private UUID id;
    private UUID jobId;
    private String title;
    private String instructions;
    private Integer durationMinutes;
    private List<QuestionResponse> questions;
}
