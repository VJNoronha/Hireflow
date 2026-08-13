package com.hireflow.backend.dto;

import com.hireflow.backend.domain.JobStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JobResponse {
    private UUID id;
    private String title;
    private String description;
    private List<String> requirements;
    private JobStatus status;
    private LocalDateTime createdAt;
}
