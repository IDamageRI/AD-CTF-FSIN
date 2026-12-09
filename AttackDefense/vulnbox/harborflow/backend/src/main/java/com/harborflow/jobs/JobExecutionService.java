package com.harborflow.jobs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harborflow.cache.VesselCache;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.documents.entity.Document;
import com.harborflow.documents.entity.DocumentVersion;
import com.harborflow.documents.repository.DocumentRepository;
import com.harborflow.documents.repository.DocumentVersionRepository;
import com.harborflow.documents.storage.DocumentStorage;
import com.harborflow.integration.service.IntegrationProcessor;
import com.harborflow.reports.service.ReportGenerator;
import com.harborflow.vessels.entity.Vessel;
import com.harborflow.vessels.repository.VesselRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class JobExecutionService {
    private final JobRepository jobRepository;
    private final IntegrationProcessor integrationProcessor;
    private final ReportGenerator reportGenerator;
    private final ObjectMapper objectMapper;
    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository documentVersionRepository;
    private final DocumentStorage documentStorage;
    private final VesselRepository vesselRepository;
    private final VesselCache vesselCache;

    public JobExecutionService(
            JobRepository jobRepository,
            IntegrationProcessor integrationProcessor,
            ReportGenerator reportGenerator,
            ObjectMapper objectMapper,
            DocumentRepository documentRepository,
            DocumentVersionRepository documentVersionRepository,
            DocumentStorage documentStorage,
            VesselRepository vesselRepository,
            VesselCache vesselCache
    ) {
        this.jobRepository = jobRepository;
        this.integrationProcessor = integrationProcessor;
        this.reportGenerator = reportGenerator;
        this.objectMapper = objectMapper;
        this.documentRepository = documentRepository;
        this.documentVersionRepository = documentVersionRepository;
        this.documentStorage = documentStorage;
        this.vesselRepository = vesselRepository;
        this.vesselCache = vesselCache;
    }

    @Transactional
    public Map<String, Object> processNextQueuedJob() {
        return jobRepository.findFirstByStatusOrderByCreatedAtAsc(JobStatus.QUEUED)
                .map(job -> {
                    process(job);
                    return toResponse(job, true);
                })
                .orElseGet(() -> Map.of("processed", false, "status", "IDLE"));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> stats() {
        return Map.of(
                "queued", jobRepository.countByStatus(JobStatus.QUEUED),
                "running", jobRepository.countByStatus(JobStatus.RUNNING),
                "succeeded", jobRepository.countByStatus(JobStatus.SUCCEEDED),
                "failed", jobRepository.countByStatus(JobStatus.FAILED)
        );
    }

    void process(JobEntity job) {
        try {
            job.markRunning();
            String result = switch (job.getJobType()) {
                case IMPORT_PAYLOAD, REPLAY_INTEGRATION -> processIntegrationJob(job);
                case GENERATE_REPORT -> reportGenerator.generate(job.getPayload());
                case PROCESS_DOCUMENT -> processDocumentJob(job);
                case REFRESH_VESSEL_CACHE -> refreshVesselCache(job);
            };
            job.markSucceeded(result);
        } catch (Exception ex) {
            job.markFailed(ex.getMessage());
        }
    }

    private String processIntegrationJob(JobEntity job) throws Exception {
        JsonNode node = objectMapper.readTree(job.getPayload());
        UUID payloadId = UUID.fromString(node.get("payloadId").asText());
        return integrationProcessor.processPayload(job.getOrganizationId(), payloadId);
    }

    private String processDocumentJob(JobEntity job) throws Exception {
        JsonNode node = objectMapper.readTree(job.getPayload());
        UUID documentId = UUID.fromString(node.get("documentId").asText());
        int requestedVersionNo = node.hasNonNull("versionNo") ? node.get("versionNo").asInt() : -1;

        Document document = documentRepository.findByIdAndOrganizationId(documentId, job.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + documentId));
        DocumentVersion version = documentVersionRepository.findFirstByDocumentIdOrderByVersionNoDesc(document.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Document version not found: " + document.getId()));

        byte[] content = documentStorage.read(version.getFilePath());
        String mediaType = mediaType(version.getFilePath());
        String checksum = sha256Hex(content);
        String filename = Path.of(version.getFilePath()).getFileName().toString();
        long sizeBytes = content.length;
        String previewText = previewText(content, mediaType);

        document.setStatus("ACTIVE");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "PROCESSED");
        result.put("documentId", document.getId());
        result.put("organizationId", document.getOrganizationId());
        result.put("requestedVersionNo", requestedVersionNo);
        result.put("processedVersionNo", version.getVersionNo());
        result.put("documentType", document.getDocumentType());
        result.put("mediaType", mediaType);
        result.put("filename", filename);
        result.put("filePath", version.getFilePath());
        result.put("sizeBytes", sizeBytes);
        result.put("sha256", checksum);
        result.put("previewText", previewText);
        result.put("processedAt", version.getCreatedAt());
        return objectMapper.writeValueAsString(result);
    }

    private String refreshVesselCache(JobEntity job) throws Exception {
        JsonNode node = objectMapper.readTree(job.getPayload());
        String scope = node.hasNonNull("scope") ? node.get("scope").asText() : "single";

        if ("single".equalsIgnoreCase(scope) && node.hasNonNull("vesselId")) {
            UUID vesselId = UUID.fromString(node.get("vesselId").asText());
            Vessel vessel = vesselRepository.findByIdAndOrganizationId(vesselId, job.getOrganizationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Vessel not found: " + vesselId));
            vesselCache.put(vessel.getId().toString(), objectMapper.writeValueAsString(toVesselSummary(vessel)));

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "REFRESHED");
            result.put("scope", "single");
            result.put("organizationId", job.getOrganizationId());
            result.put("vesselId", vessel.getId());
            result.put("cachedKey", vessel.getId().toString());
            return objectMapper.writeValueAsString(result);
        }

        List<Map<String, Object>> summaries = vesselRepository.findByOrganizationId(job.getOrganizationId()).stream()
                .map(this::toVesselSummary)
                .toList();
        String cacheKey = "org:" + job.getOrganizationId();
        vesselCache.put(cacheKey, objectMapper.writeValueAsString(summaries));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "REFRESHED");
        result.put("scope", "organization");
        result.put("organizationId", job.getOrganizationId());
        result.put("cachedKey", cacheKey);
        result.put("vesselCount", summaries.size());
        return objectMapper.writeValueAsString(result);
    }

    private Map<String, Object> toResponse(JobEntity job, boolean processed) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("processed", processed);
        response.put("id", job.getId());
        response.put("organizationId", job.getOrganizationId());
        response.put("jobType", job.getJobType());
        response.put("status", job.getStatus());
        response.put("result", job.getResult());
        response.put("errorMessage", job.getErrorMessage());
        response.put("startedAt", job.getStartedAt());
        response.put("finishedAt", job.getFinishedAt());
        return response;
    }

    private Map<String, Object> toVesselSummary(Vessel vessel) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("id", vessel.getId());
        summary.put("organizationId", vessel.getOrganizationId());
        summary.put("imoNumber", vessel.getImoNumber());
        summary.put("mmsi", vessel.getMmsi());
        summary.put("name", vessel.getName());
        summary.put("type", vessel.getType());
        summary.put("flagCountry", vessel.getFlagCountry());
        summary.put("buildYear", vessel.getBuildYear());
        summary.put("grossTonnage", vessel.getGrossTonnage());
        summary.put("deadweight", vessel.getDeadweight());
        summary.put("cargoCapacity", vessel.getCargoCapacity());
        summary.put("maxDraft", vessel.getMaxDraft());
        summary.put("status", vessel.getStatus());
        return summary;
    }

    private String mediaType(String filePath) {
        String lower = filePath == null ? "" : filePath.toLowerCase();
        if (lower.endsWith(".pdf")) {
            return "application/pdf";
        }
        if (lower.endsWith(".txt")) {
            return "text/plain";
        }
        if (lower.endsWith(".csv")) {
            return "text/csv";
        }
        if (lower.endsWith(".json")) {
            return "application/json";
        }
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        return "application/octet-stream";
    }

    private String previewText(byte[] content, String mediaType) {
        if (!mediaType.startsWith("text/") && !"application/json".equals(mediaType)) {
            return "";
        }
        String value = new String(content, StandardCharsets.UTF_8).replace('\r', ' ').replace('\n', ' ');
        return value.length() > 120 ? value.substring(0, 120) : value;
    }

    private String sha256Hex(byte[] content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content);
            StringBuilder builder = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                builder.append(String.format("%02x", value));
            }
            return builder.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Could not calculate SHA-256", ex);
        }
    }
}
