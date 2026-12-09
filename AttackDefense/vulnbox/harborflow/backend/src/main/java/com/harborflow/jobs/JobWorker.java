package com.harborflow.jobs;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "harborflow.jobs.embedded-worker-enabled", havingValue = "true", matchIfMissing = true)
public class JobWorker {
    private final JobExecutionService jobExecutionService;

    public JobWorker(JobExecutionService jobExecutionService) {
        this.jobExecutionService = jobExecutionService;
    }

    @Scheduled(fixedDelayString = "${harborflow.jobs.poll-delay-ms:5000}")
    public void pollOnce() {
        jobExecutionService.processNextQueuedJob();
    }
}
