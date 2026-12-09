package com.harborflow.reports.service;

import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresDocumentAccess;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.authorization.RequiresVoyageAccess;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.common.token.TokenPurpose;
import com.harborflow.common.token.TokenService;
import com.harborflow.documents.entity.Document;
import com.harborflow.documents.repository.DocumentRepository;
import com.harborflow.jobs.JobService;
import com.harborflow.jobs.JobType;
import com.harborflow.reports.bundle.DocumentBundleAssembler;
import com.harborflow.reports.dto.CreateReportExportRequest;
import com.harborflow.reports.dto.ReportDownload;
import com.harborflow.reports.dto.ReportExportResponse;
import com.harborflow.reports.entity.ReportExport;
import com.harborflow.reports.repository.ReportExportRepository;
import com.harborflow.reports.storage.ReportStorage;
import com.harborflow.voyages.entity.Voyage;
import com.harborflow.voyages.repository.VoyageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.List;
import java.util.UUID;

@Service
public class ReportExportService {
    private final ReportExportRepository reportExportRepository;
    private final TokenService tokenService;
    private final JobService jobService;
    private final PermissionService permissionService;
    private final ReportStorage reportStorage;
    private final DocumentRepository documentRepository;
    private final VoyageRepository voyageRepository;
    private final DocumentBundleAssembler documentBundleAssembler;

    public ReportExportService(
            ReportExportRepository reportExportRepository,
            TokenService tokenService,
            JobService jobService,
            PermissionService permissionService,
            ReportStorage reportStorage,
            DocumentRepository documentRepository,
            VoyageRepository voyageRepository,
            DocumentBundleAssembler documentBundleAssembler
    ) {
        this.reportExportRepository = reportExportRepository;
        this.tokenService = tokenService;
        this.jobService = jobService;
        this.permissionService = permissionService;
        this.reportStorage = reportStorage;
        this.documentRepository = documentRepository;
        this.voyageRepository = voyageRepository;
        this.documentBundleAssembler = documentBundleAssembler;
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER"})
    public ReportExportResponse request(UUID orgId, CreateReportExportRequest request) {
        ReportExport export = new ReportExport();
        export.setOrganizationId(orgId);
        export.setCreatedBy(permissionService.currentUserId());
        export.setUpdatedBy(permissionService.currentUserId());
        export.setExportType(request.exportType());
        export.setTargetType(request.targetType());
        export.setTargetId(request.targetId());
        export.setSourceSnapshot(resolveExportSourceSnapshot(orgId, request.targetType(), request.targetId()));
        export.setOutputFormat(resolveOutputFormat(request));
        export.setDownloadToken(tokenService.issue(TokenPurpose.REPORT_EXPORT));
        export.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));
        ReportExport saved = reportExportRepository.save(export);
        jobService.enqueue(orgId, JobType.GENERATE_REPORT, "{\"exportId\":\"" + saved.getId() + "\"}");
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "VIEWER"})
    public ReportExportResponse get(UUID orgId, UUID exportId) {
        return reportExportRepository.findByIdAndOrganizationId(exportId, orgId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Report export not found: " + exportId));
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "VIEWER"})
    public List<ReportExportResponse> list(UUID orgId) {
        return reportExportRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ReportDownload download(String token) {
        ReportExport export = reportExportRepository.findByDownloadToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Report download token not found"));
        if (!"READY".equals(export.getStatus()) || export.getFilePath() == null) {
            byte[] content = ("HarborFlow report is not ready\nexportId=" + export.getId() + "\nstatus=" + export.getStatus() + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
            return new ReportDownload("harborflow-report-not-ready.txt", "text/plain", content);
        }
        String extension = switch (export.getOutputFormat().toUpperCase()) {
            case "PDF" -> "pdf";
            case "CSV" -> "csv";
            default -> "txt";
        };
        String mediaType = switch (export.getOutputFormat().toUpperCase()) {
            case "PDF" -> "application/pdf";
            case "CSV" -> "text/csv";
            default -> "text/plain";
        };
        return new ReportDownload("harborflow-report-" + export.getId() + "." + extension, mediaType, reportStorage.read(export.getFilePath()));
    }

    private ReportExportResponse toResponse(ReportExport export) {
        return new ReportExportResponse(export.getId(), export.getOrganizationId(), export.getExportType(), export.getTargetType(), export.getTargetId(), export.getOutputFormat(), export.getStatus(), export.getDownloadToken(), export.getExpiresAt(), export.getFilePath(), export.getSignature(), export.getCompletedAt());
    }

    private String resolveExportSourceSnapshot(UUID orgId, String targetType, UUID targetId) {
        String normalizedTargetType = targetType == null ? "" : targetType.trim().toUpperCase(Locale.ROOT);
        return switch (normalizedTargetType) {
            case "DOCUMENT" -> this.loadDocumentSnapshot(orgId, targetId);
            case "VOYAGE" -> this.loadVoyageSnapshot(orgId, targetId);
            default -> "targetType=%s,targetId=%s".formatted(normalizedTargetType, targetId);
        };
    }

    @Transactional(readOnly = true)
    @RequiresDocumentAccess
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "VIEWER"})
    public String loadDocumentSnapshot(UUID orgId, UUID documentId) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + documentId));
        String snapshot = "documentId=%s,documentOrgId=%s,title=%s,documentType=%s,status=%s,targetType=%s,targetId=%s"
                .formatted(
                        document.getId(),
                        document.getOrganizationId(),
                        sanitize(document.getTitle()),
                        sanitize(document.getDocumentType()),
                        sanitize(document.getStatus()),
                        sanitize(document.getTargetType()),
                        document.getTargetId()
                );
        return documentBundleAssembler.appendBundleSnapshot(document, snapshot);
    }

    @Transactional(readOnly = true)
    @RequiresVoyageAccess
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "VIEWER"})
    public String loadVoyageSnapshot(UUID orgId, UUID voyageId) {
        Voyage voyage = voyageRepository.findById(voyageId)
                .orElseThrow(() -> new ResourceNotFoundException("Voyage not found: " + voyageId));
        return "voyageId=%s,voyageOrgId=%s,voyageNumber=%s,status=%s,vesselId=%s,departurePortId=%s,arrivalPortId=%s,plannedDepartureAt=%s,plannedArrivalAt=%s"
                .formatted(
                        voyage.getId(),
                        voyage.getOrganizationId(),
                        sanitize(voyage.getVoyageNumber()),
                        sanitize(voyage.getStatus()),
                        voyage.getVesselId(),
                        voyage.getDeparturePortId(),
                        voyage.getArrivalPortId(),
                        voyage.getPlannedDepartureAt(),
                        voyage.getPlannedArrivalAt()
                );
    }

    private String resolveOutputFormat(CreateReportExportRequest request) {
        if (request.outputFormat() != null && !request.outputFormat().isBlank()) {
            return request.outputFormat().trim().toUpperCase();
        }
        if (request.exportType() != null && request.exportType().endsWith("_PDF")) {
            return "PDF";
        }
        if (request.exportType() != null && request.exportType().endsWith("_CSV")) {
            return "CSV";
        }
        return "TXT";
    }

    private String sanitize(String value) {
        return value == null ? "" : value.replace('\n', ' ').replace('\r', ' ').replace(',', ';');
    }
}
