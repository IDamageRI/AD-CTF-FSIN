package com.harborflow.jobs;

import com.harborflow.authorization.PermissionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class JobService {
    private final JobRepository jobRepository;
    private final PermissionService permissionService;

    public JobService(JobRepository jobRepository, PermissionService permissionService) {
        this.jobRepository = jobRepository;
        this.permissionService = permissionService;
    }

    @Transactional
    public JobEntity enqueue(UUID orgId, JobType jobType, String payload) {
        JobEntity job = new JobEntity();
        job.setOrganizationId(orgId);
        job.setCreatedBy(permissionService.currentUserId());
        job.setUpdatedBy(permissionService.currentUserId());
        job.setJobType(jobType);
        job.setPayload(payload);
        return jobRepository.save(job);
    }
}
