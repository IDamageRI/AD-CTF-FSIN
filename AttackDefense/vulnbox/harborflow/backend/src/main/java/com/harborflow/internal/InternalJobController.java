package com.harborflow.internal;

import com.harborflow.jobs.JobExecutionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class InternalJobController {
    private final JobExecutionService jobExecutionService;

    public InternalJobController(JobExecutionService jobExecutionService) {
        this.jobExecutionService = jobExecutionService;
    }

    @PostMapping("/internal/jobs/process-next")
    Map<String, Object> processNext() {
        return jobExecutionService.processNextQueuedJob();
    }

    @GetMapping("/internal/jobs/stats")
    Map<String, Object> stats() {
        return jobExecutionService.stats();
    }
}
