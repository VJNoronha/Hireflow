package com.hireflow.backend.repository;

import com.hireflow.backend.domain.Application;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ApplicationRepository extends JpaRepository<Application, UUID> {
    Page<Application> findByJobId(UUID jobId, Pageable pageable);
    List<Application> findByCandidateId(UUID candidateId);
    Optional<Application> findByJobIdAndCandidateId(UUID jobId, UUID candidateId);
    boolean existsByJobIdAndCandidateId(UUID jobId, UUID candidateId);
}
