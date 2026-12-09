package com.harborflow.reports.controller;

import com.harborflow.reports.dto.ReportDownload;
import com.harborflow.reports.service.ReportExportService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReportDownloadController {
    private final ReportExportService reportExportService;

    public ReportDownloadController(ReportExportService reportExportService) {
        this.reportExportService = reportExportService;
    }

    @GetMapping(path = "/api/v1/reports/download/{token}")
    ResponseEntity<byte[]> download(@PathVariable String token) {
        ReportDownload download = reportExportService.download(token);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=" + download.filename())
                .header("Content-Type", download.mediaType())
                .body(download.content());
    }
}
