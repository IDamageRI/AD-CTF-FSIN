package com.harborflow.jobs;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface JobRepository extends JpaRepository<JobEntity, UUID> {
    Optional<JobEntity> findFirstByStatusOrderByCreatedAtAsc(JobStatus status);

    long countByStatus(JobStatus status);
}
