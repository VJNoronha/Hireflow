package com.hireflow.backend.service;

import com.hireflow.backend.client.AiServiceClient;
import com.hireflow.backend.domain.*;
import com.hireflow.backend.dto.*;
import com.hireflow.backend.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
@Slf4j
public class JobService {

    private final JobRepository jobRepository;
    private final CandidateRepository candidateRepository;
    private final ApplicationRepository applicationRepository;
    private final AiServiceClient aiServiceClient;
    private final KafkaProducerService kafkaProducer;

    public JobService(JobRepository jobRepository,
                      CandidateRepository candidateRepository,
                      ApplicationRepository applicationRepository,
                      AiServiceClient aiServiceClient,
                      KafkaProducerService kafkaProducer) {
        this.jobRepository = jobRepository;
        this.candidateRepository = candidateRepository;
        this.applicationRepository = applicationRepository;
        this.aiServiceClient = aiServiceClient;
        this.kafkaProducer = kafkaProducer;
    }

    @CacheEvict(value = "jobs", allEntries = true)
    public JobResponse createJob(JobRequest request) {
        Job job = Job.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .requirements(request.getRequirements())
                .status(JobStatus.OPEN)
                .build();

        job = jobRepository.save(job);
        log.info("Created new job: {} (ID: {})", job.getTitle(), job.getId());

        // Publish event to Kafka
        kafkaProducer.sendEvent("recruitment-events", "JOB_CREATED", job.getId().toString());

        return mapToJobResponse(job);
    }

    @Cacheable(value = "jobs", key = "#pageable.pageNumber + '-' + #pageable.pageSize")
    @Transactional(readOnly = true)
    public Page<JobResponse> listJobs(Pageable pageable) {
        log.info("Fetching jobs from database (cache miss)");
        return jobRepository.findByStatus(JobStatus.OPEN, pageable)
                .map(this::mapToJobResponse);
    }

    @Transactional(readOnly = true)
    public JobResponse getJobById(UUID id) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Job not found with ID: " + id));
        return mapToJobResponse(job);
    }

    public ApplicationResponse applyToJob(UUID jobId, ApplyRequest request, UUID userId) {
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException("Job not found with ID: " + jobId));

        if (job.getStatus() != JobStatus.OPEN) {
            throw new IllegalArgumentException("Cannot apply to a closed job posting.");
        }

        Candidate candidate = candidateRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Candidate profile not found for user ID: " + userId));

        if (applicationRepository.existsByJobIdAndCandidateId(jobId, candidate.getId())) {
            throw new IllegalArgumentException("You have already applied to this job.");
        }

        // Update candidate's resume details
        if (request.getResumeUrl() != null) {
            candidate.setResumeUrl(request.getResumeUrl());
        }

        // Call FastAPI AI Service to parse and evaluate resume match
        log.info("Calling AI service to evaluate resume for job: {}", job.getTitle());
        String jobRequirementsText = String.join(", ", job.getRequirements()) + ". " + job.getDescription();
        AiServiceClient.ResumeAnalysisResponse analysis = aiServiceClient.analyzeResume(request.getResumeText(), jobRequirementsText);
        
        // Save candidate's extracted skills
        candidate.setExtractedSkills(analysis.getExtracted_skills());
        candidateRepository.save(candidate);

        // Determine initial application status (if resume score > 75, set to REVIEW or SHORTLISTED, otherwise REVIEW)
        ApplicationStatus initialStatus = ApplicationStatus.APPLIED;
        if (analysis.getMatch_score() >= 70.0) {
            initialStatus = ApplicationStatus.REVIEW;
        }

        Application application = Application.builder()
                .job(job)
                .candidate(candidate)
                .status(initialStatus)
                .aiMatchScore(analysis.getMatch_score())
                .aiFeedback(analysis.getFeedback())
                .build();

        application = applicationRepository.save(application);
        log.info("Candidate {} applied to Job: {}. AI Match Score: {}%", 
                candidate.getFullName(), job.getTitle(), analysis.getMatch_score());

        // Publish event to Kafka
        kafkaProducer.sendEvent("recruitment-events", "APPLICATION_CREATED", application.getId().toString());

        return mapToApplicationResponse(application);
    }

    @Transactional(readOnly = true)
    public Page<ApplicationResponse> getJobApplications(UUID jobId, Pageable pageable) {
        return applicationRepository.findByJobId(jobId, pageable)
                .map(this::mapToApplicationResponse);
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> getCandidateApplications(UUID userId) {
        Candidate candidate = candidateRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Candidate profile not found for user ID: " + userId));

        return applicationRepository.findByCandidateId(candidate.getId())
                .stream()
                .map(this::mapToApplicationResponse)
                .collect(Collectors.toList());
    }

    private JobResponse mapToJobResponse(Job job) {
        return JobResponse.builder()
                .id(job.getId())
                .title(job.getTitle())
                .description(job.getDescription())
                .requirements(job.getRequirements())
                .status(job.getStatus())
                .createdAt(job.getCreatedAt())
                .build();
    }

    private ApplicationResponse mapToApplicationResponse(Application app) {
        return ApplicationResponse.builder()
                .id(app.getId())
                .jobId(app.getJob().getId())
                .jobTitle(app.getJob().getTitle())
                .candidateId(app.getCandidate().getId())
                .candidateName(app.getCandidate().getFullName())
                .status(app.getStatus())
                .aiMatchScore(app.getAiMatchScore())
                .aiFeedback(app.getAiFeedback())
                .createdAt(app.getCreatedAt())
                .build();
    }
}
