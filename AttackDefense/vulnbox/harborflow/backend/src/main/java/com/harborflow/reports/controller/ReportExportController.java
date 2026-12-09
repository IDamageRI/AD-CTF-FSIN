package com.harborflow.reports.controller;

import com.harborflow.reports.dto.CreateReportExportRequest;
import com.harborflow.reports.dto.ReportExportResponse;
import com.harborflow.reports.service.ReportExportService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;
import java.util.List;

@RestController
@RequestMapping("/api/v1/orgs/{orgId}/reports/exports")
public class ReportExportController {
    private final ReportExportService reportExportService;

    public ReportExportController(ReportExportService reportExportService) {
        this.reportExportService = reportExportService;
    }

    @PostMapping
    ReportExportResponse request(@PathVariable UUID orgId, @Valid @RequestBody CreateReportExportRequest request) {
        return reportExportService.request(orgId, request);
    }

    @GetMapping
    List<ReportExportResponse> list(@PathVariable UUID orgId) {
        return reportExportService.list(orgId);
    }

    @GetMapping("/{exportId}")
    ReportExportResponse get(@PathVariable UUID orgId, @PathVariable UUID exportId) {
        return reportExportService.get(orgId, exportId);
    }
}
