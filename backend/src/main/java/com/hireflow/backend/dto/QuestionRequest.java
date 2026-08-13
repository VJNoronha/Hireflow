package com.hireflow.backend.dto;

import com.hireflow.backend.domain.TestCase;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class QuestionRequest {

    @NotBlank(message = "Title is required")
    private String title;

    @NotBlank(message = "Description is required")
    private String problemDescription;

    @NotBlank(message = "Input format description is required")
    private String inputFormat;

    @NotBlank(message = "Output format description is required")
    private String outputFormat;

    @NotEmpty(message = "At least one test case is required")
    private List<TestCase> testCases;

    @Min(value = 1, message = "Max score must be at least 1")
    private Integer maxScore;
}
