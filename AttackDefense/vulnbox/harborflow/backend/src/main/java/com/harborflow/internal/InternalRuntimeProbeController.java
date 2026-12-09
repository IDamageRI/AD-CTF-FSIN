package com.harborflow.internal;

import com.harborflow.documents.entity.DocumentVersion;
import com.harborflow.documents.repository.DocumentRepository;
import com.harborflow.documents.repository.DocumentVersionRepository;
import com.harborflow.documents.storage.DocumentStorage;
import com.harborflow.organizations.entity.Organization;
import com.harborflow.organizations.repository.OrganizationRepository;
import com.harborflow.voyages.entity.Voyage;
import com.harborflow.voyages.repository.VoyageRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class InternalRuntimeProbeController {
    private static final int PREVIEW_BYTES = 192;

    private final OrganizationRepository organizationRepository;
    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository documentVersionRepository;
    private final DocumentStorage documentStorage;
    private final VoyageRepository voyageRepository;

    public InternalRuntimeProbeController(
            OrganizationRepository organizationRepository,
            DocumentRepository documentRepository,
            DocumentVersionRepository documentVersionRepository,
            DocumentStorage documentStorage,
            VoyageRepository voyageRepository
    ) {
        this.organizationRepository = organizationRepository;
        this.documentRepository = documentRepository;
        this.documentVersionRepository = documentVersionRepository;
        this.documentStorage = documentStorage;
        this.voyageRepository = voyageRepository;
    }

    @GetMapping("/internal/runtime/discovery")
    Map<String, Object> discovery() {
        Organization latestOrganization = organizationRepository.findTopByOrderByCreatedAtDesc().orElse(null);
        var latestDocument = documentRepository.findTopByOrderByCreatedAtDesc().orElse(null);

        return Map.of(
                "time", Instant.now(),
                "latestOrganizationId", latestOrganization == null ? "" : latestOrganization.getId().toString(),
                "latestDocumentId", latestDocument == null ? "" : latestDocument.getId().toString(),
                "latestDocumentOrgId", latestDocument == null ? "" : latestDocument.getOrganizationId().toString()
        );
    }

    @GetMapping("/internal/runtime/documents/{documentId}")
    Map<String, Object> documentProbe(@PathVariable UUID documentId) {
        return documentRepository.findById(documentId)
                .map(document -> {
                    DocumentVersion latestVersion = documentVersionRepository
                            .findFirstByDocumentIdOrderByVersionNoDesc(documentId)
                            .orElse(null);
                    byte[] bytes = latestVersion == null ? new byte[0] : documentStorage.read(latestVersion.getFilePath());
                    byte[] previewBytes = bytes.length <= PREVIEW_BYTES ? bytes : java.util.Arrays.copyOf(bytes, PREVIEW_BYTES);
                    Map<String, Object> view = new LinkedHashMap<>();
                    view.put("documentId", document.getId());
                    view.put("organizationId", document.getOrganizationId());
                    view.put("title", document.getTitle());
                    view.put("documentType", document.getDocumentType());
                    view.put("status", document.getStatus());
                    view.put("targetType", document.getTargetType());
                    view.put("targetId", document.getTargetId());
                    view.put("latestVersionNo", latestVersion == null ? 0 : latestVersion.getVersionNo());
                    view.put("filePath", latestVersion == null ? "" : latestVersion.getFilePath());
                    view.put("sizeBytes", bytes.length);
                    view.put("contentPreviewUtf8", new String(previewBytes, StandardCharsets.UTF_8));
                    view.put("contentPreviewBase64", Base64.getEncoder().encodeToString(previewBytes));
                    return view;
                })
                .orElseGet(() -> Map.of("documentId", documentId, "status", "NOT_FOUND"));
    }

    @GetMapping("/internal/runtime/orgs/{orgId}")
    Map<String, Object> orgProbe(@PathVariable UUID orgId) {
        return organizationRepository.findById(orgId)
                .map(organization -> Map.<String, Object>of(
                        "organizationId", organization.getId(),
                        "slug", organization.getSlug(),
                        "name", organization.getName(),
                        "status", organization.getStatus(),
                        "voyages", voyageRepository.findTop5ByOrganizationIdOrderByCreatedAtDesc(orgId).stream()
                                .map(this::voyageView)
                                .toList()
                ))
                .orElseGet(() -> Map.of("organizationId", orgId, "status", "NOT_FOUND", "voyages", List.of()));
    }

    private Map<String, Object> voyageView(Voyage voyage) {
        return Map.of(
                "id", voyage.getId(),
                "organizationId", voyage.getOrganizationId(),
                "voyageNumber", voyage.getVoyageNumber(),
                "status", voyage.getStatus(),
                "vesselId", voyage.getVesselId(),
                "departurePortId", voyage.getDeparturePortId(),
                "arrivalPortId", voyage.getArrivalPortId(),
                "plannedDepartureAt", voyage.getPlannedDepartureAt(),
                "plannedArrivalAt", voyage.getPlannedArrivalAt()
        );
    }
}
