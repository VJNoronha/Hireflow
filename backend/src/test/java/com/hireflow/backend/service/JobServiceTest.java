package com.hireflow.backend.service;

import com.hireflow.backend.client.AiServiceClient;
import com.hireflow.backend.domain.*;
import com.hireflow.backend.dto.*;
import com.hireflow.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JobServiceTest {

    @Mock
    private JobRepository jobRepository;

    @Mock
    private CandidateRepository candidateRepository;

    @Mock
    private ApplicationRepository applicationRepository;

    @Mock
    private AiServiceClient aiServiceClient;

    @Mock
    private KafkaProducerService kafkaProducer;

    private JobService jobService;

    @BeforeEach
    void setUp() {
        jobService = new JobService(jobRepository, candidateRepository, applicationRepository, aiServiceClient, kafkaProducer);
    }

    @Test
    void createJob_Success() {
        // Arrange
        JobRequest request = new JobRequest("Software Engineer", "Java Developer", List.of("Java", "Spring"));
        Job savedJob = Job.builder()
                .id(UUID.randomUUID())
                .title(request.getTitle())
                .description(request.getDescription())
                .requirements(request.getRequirements())
                .status(JobStatus.OPEN)
                .build();

        when(jobRepository.save(any(Job.class))).thenReturn(savedJob);

        // Act
        JobResponse response = jobService.createJob(request);

        // Assert
        assertNotNull(response);
        assertEquals(savedJob.getId(), response.getId());
        assertEquals(request.getTitle(), response.getTitle());
        verify(kafkaProducer, times(1)).sendEvent(eq("recruitment-events"), eq("JOB_CREATED"), eq(savedJob.getId().toString()));
    }

    @Test
    void listJobs_Success() {
        // Arrange
        Pageable pageable = PageRequest.of(0, 10);
        Job job = Job.builder()
                .id(UUID.randomUUID())
                .title("Developer")
                .status(JobStatus.OPEN)
                .build();
        Page<Job> page = new PageImpl<>(List.of(job));
        when(jobRepository.findByStatus(JobStatus.OPEN, pageable)).thenReturn(page);

        // Act
        Page<JobResponse> result = jobService.listJobs(pageable);

        // Assert
        assertNotNull(result);
        assertEquals(1, result.getContent().size());
        assertEquals("Developer", result.getContent().get(0).getTitle());
    }

    @Test
    void applyToJob_Success() {
        // Arrange
        UUID jobId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        ApplyRequest request = new ApplyRequest("http://resume.com", "Resume Content");

        Job job = Job.builder()
                .id(jobId)
                .title("Java Engineer")
                .description("Backend Dev")
                .requirements(List.of("Java"))
                .status(JobStatus.OPEN)
                .build();

        User user = User.builder().id(userId).email("candidate@test.com").build();
        Candidate candidate = Candidate.builder()
                .id(UUID.randomUUID())
                .user(user)
                .fullName("John Doe")
                .build();

        AiServiceClient.ResumeAnalysisResponse aiResponse = new AiServiceClient.ResumeAnalysisResponse(
                85.0, List.of("Java"), "Match looks good!"
        );

        Application savedApp = Application.builder()
                .id(UUID.randomUUID())
                .job(job)
                .candidate(candidate)
                .status(ApplicationStatus.REVIEW)
                .aiMatchScore(85.0)
                .aiFeedback("Match looks good!")
                .build();

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(candidateRepository.findByUserId(userId)).thenReturn(Optional.of(candidate));
        when(applicationRepository.existsByJobIdAndCandidateId(jobId, candidate.getId())).thenReturn(false);
        when(aiServiceClient.analyzeResume(eq(request.getResumeText()), anyString())).thenReturn(aiResponse);
        when(applicationRepository.save(any(Application.class))).thenReturn(savedApp);

        // Act
        ApplicationResponse response = jobService.applyToJob(jobId, request, userId);

        // Assert
        assertNotNull(response);
        assertEquals(savedApp.getId(), response.getId());
        assertEquals(85.0, response.getAiMatchScore());
        assertEquals(ApplicationStatus.REVIEW, response.getStatus());
        verify(candidateRepository, times(1)).save(candidate);
        verify(kafkaProducer, times(1)).sendEvent(eq("recruitment-events"), eq("APPLICATION_CREATED"), eq(savedApp.getId().toString()));
    }

    @Test
    void applyToJob_AlreadyApplied_ThrowsException() {
        // Arrange
        UUID jobId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        ApplyRequest request = new ApplyRequest("http://resume.com", "Resume Content");

        Job job = Job.builder().id(jobId).status(JobStatus.OPEN).build();
        Candidate candidate = Candidate.builder().id(UUID.randomUUID()).build();

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(candidateRepository.findByUserId(userId)).thenReturn(Optional.of(candidate));
        when(applicationRepository.existsByJobIdAndCandidateId(jobId, candidate.getId())).thenReturn(true);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> jobService.applyToJob(jobId, request, userId));
    }

    @Test
    void applyToJob_ClosedJob_ThrowsException() {
        // Arrange
        UUID jobId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        ApplyRequest request = new ApplyRequest("http://resume.com", "Resume Content");

        Job job = Job.builder().id(jobId).status(JobStatus.CLOSED).build();

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> jobService.applyToJob(jobId, request, userId));
    }
}
