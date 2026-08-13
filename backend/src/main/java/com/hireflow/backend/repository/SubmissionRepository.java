package com.hireflow.backend.repository;

import com.hireflow.backend.domain.Submission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SubmissionRepository extends JpaRepository<Submission, UUID> {
    List<Submission> findByApplicationId(UUID applicationId);
    Optional<Submission> findByApplicationIdAndQuestionId(UUID applicationId, UUID questionId);
}
