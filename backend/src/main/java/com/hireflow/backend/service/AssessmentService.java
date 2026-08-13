package com.hireflow.backend.service;

import com.hireflow.backend.domain.*;
import com.hireflow.backend.dto.*;
import com.hireflow.backend.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
@Slf4j
public class AssessmentService {

    private final AssessmentRepository assessmentRepository;
    private final QuestionRepository questionRepository;
    private final SubmissionRepository submissionRepository;
    private final ApplicationRepository applicationRepository;
    private final JobRepository jobRepository;
    private final SandboxExecutor sandboxExecutor;
    private final KafkaProducerService kafkaProducer;

    public AssessmentService(AssessmentRepository assessmentRepository,
                             QuestionRepository questionRepository,
                             SubmissionRepository submissionRepository,
                             ApplicationRepository applicationRepository,
                             JobRepository jobRepository,
                             SandboxExecutor sandboxExecutor,
                             KafkaProducerService kafkaProducer) {
        this.assessmentRepository = assessmentRepository;
        this.questionRepository = questionRepository;
        this.submissionRepository = submissionRepository;
        this.applicationRepository = applicationRepository;
        this.jobRepository = jobRepository;
        this.sandboxExecutor = sandboxExecutor;
        this.kafkaProducer = kafkaProducer;
    }

    public AssessmentResponse createAssessment(AssessmentRequest request) {
        Job job = jobRepository.findById(request.getJobId())
                .orElseThrow(() -> new IllegalArgumentException("Job not found with ID: " + request.getJobId()));

        if (assessmentRepository.findByJobId(request.getJobId()).isPresent()) {
            throw new IllegalArgumentException("An assessment already exists for this job posting.");
        }

        Assessment assessment = Assessment.builder()
                .job(job)
                .title(request.getTitle())
                .instructions(request.getInstructions())
                .durationMinutes(request.getDurationMinutes())
                .build();

        assessment = assessmentRepository.save(assessment);
        log.info("Created assessment '{}' for job ID: {}", assessment.getTitle(), job.getId());

        return mapToAssessmentResponse(assessment, new ArrayList<>());
    }

    public QuestionResponse addQuestionToAssessment(UUID assessmentId, QuestionRequest request) {
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found with ID: " + assessmentId));

        Question question = Question.builder()
                .assessment(assessment)
                .title(request.getTitle())
                .problemDescription(request.getProblemDescription())
                .inputFormat(request.getInputFormat())
                .outputFormat(request.getOutputFormat())
                .testCases(request.getTestCases())
                .maxScore(request.getMaxScore())
                .build();

        question = questionRepository.save(question);
        log.info("Added question '{}' (Max score: {}) to assessment ID: {}", 
                question.getTitle(), question.getMaxScore(), assessmentId);

        return mapToQuestionResponse(question);
    }

    @Transactional(readOnly = true)
    public AssessmentResponse getAssessmentByJobId(UUID jobId) {
        Assessment assessment = assessmentRepository.findByJobId(jobId)
                .orElseThrow(() -> new IllegalArgumentException("No assessment linked to job ID: " + jobId));

        List<Question> questions = questionRepository.findByAssessmentId(assessment.getId());

        return mapToAssessmentResponse(assessment, questions);
    }

    public SubmissionResponse submitAssessmentCode(AssessmentSubmissionRequest request) {
        Application application = applicationRepository.findById(request.getApplicationId())
                .orElseThrow(() -> new IllegalArgumentException("Application not found with ID: " + request.getApplicationId()));

        Question question = questionRepository.findById(request.getQuestionId())
                .orElseThrow(() -> new IllegalArgumentException("Question not found with ID: " + request.getQuestionId()));

        // Double check if question belongs to the assessment associated with application's job
        Assessment assessment = assessmentRepository.findByJobId(application.getJob().getId())
                .orElseThrow(() -> new IllegalArgumentException("No assessment linked to this job."));

        if (!question.getAssessment().getId().equals(assessment.getId())) {
            throw new IllegalArgumentException("The question does not belong to the assessment for this job.");
        }

        // Verify if candidate has already submitted a response for this question in this application
        Optional<Submission> existing = submissionRepository.findByApplicationIdAndQuestionId(
                application.getId(), question.getId());
        if (existing.isPresent()) {
            throw new IllegalArgumentException("You have already submitted an answer for this question.");
        }

        List<TestCase> testCases = question.getTestCases();
        if (testCases == null || testCases.isEmpty()) {
            throw new IllegalStateException("Question has no test cases configured.");
        }

        int passedCount = 0;
        StringBuilder compilerLogs = new StringBuilder();
        boolean metError = false;

        log.info("Executing candidate submission sandbox for Question ID: {}, Lang: {}", question.getId(), request.getLanguage());

        for (int i = 0; i < testCases.size(); i++) {
            TestCase tc = testCases.get(i);
            // Run sandbox container with 10-second timeout limit
            ExecutionResult result = sandboxExecutor.execute(request.getSubmittedCode(), request.getLanguage(), tc.getInput(), 10);
            
            if (result.isTimeout()) {
                metError = true;
                compilerLogs.append(String.format("Test Case %d: FAILED. Timeout Limit Exceeded.\n", i + 1));
            } else if (result.getExitCode() != 0) {
                metError = true;
                compilerLogs.append(String.format("Test Case %d: FAILED. Exit code %d. Logs: %s\n", 
                        i + 1, result.getExitCode(), result.getError()));
            } else {
                boolean match = matchOutput(result.getOutput(), tc.getOutput());
                if (match) {
                    passedCount++;
                    compilerLogs.append(String.format("Test Case %d: PASSED.\n", i + 1));
                } else {
                    compilerLogs.append(String.format("Test Case %d: FAILED. Expected: [%s], Got: [%s]\n", 
                            i + 1, tc.getOutput().trim(), result.getOutput().trim()));
                }
            }
        }

        double scoreRatio = (double) passedCount / testCases.size();
        double earnedScore = question.getMaxScore() * scoreRatio;
        
        SubmissionStatus submissionStatus = (metError && passedCount == 0) ? SubmissionStatus.FAILED : SubmissionStatus.SUCCESS;

        Submission submission = Submission.builder()
                .application(application)
                .question(question)
                .submittedCode(request.getSubmittedCode())
                .language(request.getLanguage())
                .status(submissionStatus)
                .score(earnedScore)
                .compilerOutput(compilerLogs.toString())
                .build();

        submission = submissionRepository.save(submission);
        log.info("Saved submission (ID: {}) with score: {}/{}", submission.getId(), earnedScore, question.getMaxScore());

        // Check if all questions in the assessment have been answered
        List<Question> totalQuestions = questionRepository.findByAssessmentId(assessment.getId());
        List<Submission> candidateSubmissions = submissionRepository.findByApplicationId(application.getId());

        if (candidateSubmissions.size() == totalQuestions.size()) {
            application.setStatus(ApplicationStatus.REVIEW);
            applicationRepository.save(application);
            log.info("All assessment questions submitted for Application ID: {}. Marking status as REVIEW", application.getId());
            
            // Publish event to Kafka
            kafkaProducer.sendEvent("recruitment-events", "ASSESSMENT_SUBMITTED", application.getId().toString());
        }

        return mapToSubmissionResponse(submission);
    }

    private boolean matchOutput(String actual, String expected) {
        if (actual == null || expected == null) {
            return false;
        }
        String cleanActual = actual.trim().replace("\r\n", "\n");
        String cleanExpected = expected.trim().replace("\r\n", "\n");
        return cleanActual.equalsIgnoreCase(cleanExpected);
    }

    private AssessmentResponse mapToAssessmentResponse(Assessment assessment, List<Question> questions) {
        List<QuestionResponse> questionResponses = questions.stream()
                .map(this::mapToQuestionResponse)
                .collect(Collectors.toList());

        return AssessmentResponse.builder()
                .id(assessment.getId())
                .jobId(assessment.getJob().getId())
                .title(assessment.getTitle())
                .instructions(assessment.getInstructions())
                .durationMinutes(assessment.getDurationMinutes())
                .questions(questionResponses)
                .build();
    }

    private QuestionResponse mapToQuestionResponse(Question question) {
        return QuestionResponse.builder()
                .id(question.getId())
                .title(question.getTitle())
                .problemDescription(question.getProblemDescription())
                .inputFormat(question.getInputFormat())
                .outputFormat(question.getOutputFormat())
                .maxScore(question.getMaxScore())
                .build();
    }

    private SubmissionResponse mapToSubmissionResponse(Submission submission) {
        return SubmissionResponse.builder()
                .id(submission.getId())
                .applicationId(submission.getApplication().getId())
                .questionId(submission.getQuestion().getId())
                .submittedCode(submission.getSubmittedCode())
                .language(submission.getLanguage())
                .status(submission.getStatus())
                .score(submission.getScore())
                .compilerOutput(submission.getCompilerOutput())
                .submittedAt(submission.getSubmittedAt())
                .build();
    }
}
