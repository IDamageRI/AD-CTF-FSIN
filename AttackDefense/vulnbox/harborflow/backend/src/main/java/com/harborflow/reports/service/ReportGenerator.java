package com.harborflow.reports.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.reports.entity.ReportExport;
import com.harborflow.reports.repository.ReportExportRepository;
import com.harborflow.reports.renderer.RenderedReport;
import com.harborflow.reports.renderer.ReportRendererRegistry;
import com.harborflow.reports.signer.ReportSigner;
import com.harborflow.reports.storage.ReportStorage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class ReportGenerator {
    private final ReportExportRepository reportExportRepository;
    private final ReportSigner reportSigner;
    private final ReportStorage reportStorage;
    private final ReportRendererRegistry reportRendererRegistry;
    private final ObjectMapper objectMapper;

    public ReportGenerator(ReportExportRepository reportExportRepository, ReportSigner reportSigner, ReportStorage reportStorage, ReportRendererRegistry reportRendererRegistry, ObjectMapper objectMapper) {
        this.reportExportRepository = reportExportRepository;
        this.reportSigner = reportSigner;
        this.reportStorage = reportStorage;
        this.reportRendererRegistry = reportRendererRegistry;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public String generate(String jobPayload) throws Exception {
        JsonNode node = objectMapper.readTree(jobPayload);
        UUID exportId = UUID.fromString(node.get("exportId").asText());
        ReportExport export = reportExportRepository.findById(exportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report export not found: " + exportId));
        RenderedReport rendered = reportRendererRegistry.render(export);
        export.setFilePath(reportStorage.save(export, rendered.extension(), rendered.content()));
        export.setSignature(reportSigner.sign(export));
        export.setStatus("READY");
        export.setCompletedAt(Instant.now());
        return "{\"status\":\"READY\",\"exportId\":\"" + export.getId() + "\",\"filePath\":\"" + export.getFilePath() + "\"}";
    }
}
