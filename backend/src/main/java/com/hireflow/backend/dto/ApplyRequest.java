package com.hireflow.backend.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApplyRequest {

    private String resumeUrl;

    @NotBlank(message = "Resume content is required for AI evaluation")
    private String resumeText;
}
