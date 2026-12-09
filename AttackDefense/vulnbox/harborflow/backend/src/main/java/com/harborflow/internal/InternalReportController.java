package com.harborflow.internal;

import com.harborflow.reports.repository.ReportExportRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
public class InternalReportController {
    private final ReportExportRepository reportExportRepository;

    public InternalReportController(ReportExportRepository reportExportRepository) {
        this.reportExportRepository = reportExportRepository;
    }

    @GetMapping("/internal/reports/summary")
    Map<String, Object> summary() {
        return Map.of(
                "queued", reportExportRepository.countByStatus("QUEUED"),
                "ready", reportExportRepository.countByStatus("READY"),
                "total", reportExportRepository.count()
        );
    }

    @GetMapping("/internal/reports/{id}/status")
    Map<String, Object> status(@PathVariable UUID id) {
        return reportExportRepository.findById(id)
                .map(export -> Map.<String, Object>of(
                        "id", export.getId(),
                        "organizationId", export.getOrganizationId(),
                        "status", export.getStatus(),
                        "filePath", export.getFilePath() == null ? "" : export.getFilePath(),
                        "completedAt", export.getCompletedAt() == null ? "" : export.getCompletedAt()
                ))
                .orElseGet(() -> Map.of("id", id, "status", "NOT_FOUND"));
    }
}
