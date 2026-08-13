package com.hireflow.backend.client;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
@Slf4j
public class AiServiceClient {

    private final RestClient restClient;

    public AiServiceClient(@Value("${app.ai-service.url}") String aiServiceUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(aiServiceUrl)
                .build();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ResumeAnalysisRequest {
        private String resume_text;
        private String job_description;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ResumeAnalysisResponse {
        private Double match_score;
        private List<String> extracted_skills;
        private String feedback;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AnswerEvaluationRequest {
        private String question;
        private String candidate_answer;
        private String reference_answer;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AnswerEvaluationResponse {
        private Double score;
        private String feedback;
    }

    public ResumeAnalysisResponse analyzeResume(String resumeText, String jobDescription) {
        try {
            ResumeAnalysisRequest request = ResumeAnalysisRequest.builder()
                    .resume_text(resumeText)
                    .job_description(jobDescription)
                    .build();

            return restClient.post()
                    .uri("/analyze-resume")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(ResumeAnalysisResponse.class);
        } catch (Exception e) {
            log.error("Failed to connect to FastAPI AI Service for resume analysis, falling back to basic matching", e);
            // Fallback response if the FastAPI service is down
            return new ResumeAnalysisResponse(50.0, List.of("Java"), "Fallback: AI evaluation temporarily unavailable.");
        }
    }

    public AnswerEvaluationResponse evaluateAnswer(String question, String candidateAnswer, String referenceAnswer) {
        try {
            AnswerEvaluationRequest request = AnswerEvaluationRequest.builder()
                    .question(question)
                    .candidate_answer(candidateAnswer)
                    .reference_answer(referenceAnswer)
                    .build();

            return restClient.post()
                    .uri("/evaluate-answer")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(AnswerEvaluationResponse.class);
        } catch (Exception e) {
            log.error("Failed to connect to FastAPI AI Service for answer evaluation", e);
            return new AnswerEvaluationResponse(0.0, "Fallback: AI evaluation temporarily unavailable.");
        }
    }
}
