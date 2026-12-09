package com.harborflow.reports.bundle;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.harborflow.documents.entity.Document;
import com.harborflow.documents.entity.DocumentVersion;
import com.harborflow.documents.repository.DocumentVersionRepository;
import com.harborflow.integration.entity.IntegrationPolicy;
import com.harborflow.integration.repository.IntegrationPolicyRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class DocumentBundleAssembler {
    private static final String REPORT_SOURCE_CODE = "INTERNAL_REPORTS";
    private static final String DEFAULT_ENTITY_TYPE = "DOCUMENT_BUNDLE";

    private final IntegrationPolicyRepository integrationPolicyRepository;
    private final ObjectMapper integrationObjectMapper;
    private final DocumentVersionRepository documentVersionRepository;
    private final BundleTemplateStorage bundleTemplateStorage;

    public DocumentBundleAssembler(
            IntegrationPolicyRepository integrationPolicyRepository,
            @Qualifier("integrationObjectMapper") ObjectMapper integrationObjectMapper,
            DocumentVersionRepository documentVersionRepository,
            BundleTemplateStorage bundleTemplateStorage
    ) {
        this.integrationPolicyRepository = integrationPolicyRepository;
        this.integrationObjectMapper = integrationObjectMapper;
        this.documentVersionRepository = documentVersionRepository;
        this.bundleTemplateStorage = bundleTemplateStorage;
    }

    public String appendBundleSnapshot(Document document, String baseSnapshot) {
        DocumentVersion version = documentVersionRepository.findFirstByDocumentIdOrderByVersionNoDesc(document.getId())
                .orElseThrow(() -> new IllegalStateException("Document version not found: " + document.getId()));
        DocumentBundleProfile profile = resolveProfile(document.getOrganizationId(), document.getTargetType());
        String coverPreview = sanitize(bundleTemplateStorage.readTemplatePreview(profile.resolvedCoverTemplate()));
        String manifestPreview = sanitize(bundleTemplateStorage.readTemplatePreview(profile.resolvedManifestTemplate()));
        String attachmentPreview = sanitize(bundleTemplateStorage.readTemplatePreview(profile.resolvedAttachmentProfile()));
        return "%s,bundleLayout=%s,bundleDocumentPath=%s,bundleCoverTemplate=%s,bundleManifestTemplate=%s,bundleAttachmentProfile=%s,bundleCoverPreview=%s,bundleManifestPreview=%s,bundleAttachmentPreview=%s"
                .formatted(
                        baseSnapshot,
                        sanitize(profile.resolvedEvidenceLayout()),
                        sanitize(version.getFilePath()),
                        sanitize(profile.resolvedCoverTemplate()),
                        sanitize(profile.resolvedManifestTemplate()),
                        sanitize(profile.resolvedAttachmentProfile()),
                        coverPreview,
                        manifestPreview,
                        attachmentPreview
                );
    }

    private DocumentBundleProfile resolveProfile(UUID organizationId, String targetType) {
        Optional<IntegrationPolicy> targetSpecific = integrationPolicyRepository
                .findTopByOrganizationIdAndSourceCodeAndEntityTypeOrderByCreatedAtDesc(
                        organizationId,
                        REPORT_SOURCE_CODE,
                        (targetType == null || targetType.isBlank() ? "GENERIC" : targetType.trim().toUpperCase()) + "_" + DEFAULT_ENTITY_TYPE
                );
        Optional<IntegrationPolicy> fallback = integrationPolicyRepository
                .findTopByOrganizationIdAndSourceCodeAndEntityTypeOrderByCreatedAtDesc(
                        organizationId,
                        REPORT_SOURCE_CODE,
                        DEFAULT_ENTITY_TYPE
                );
        if (targetSpecific.isPresent()) {
            return deserialize(targetSpecific.get());
        }
        if (fallback.isPresent()) {
            return deserialize(fallback.get());
        }
        return new DocumentBundleProfile(
                "default/cover.txt",
                "default/manifest.txt",
                "default/attachment.txt",
                "STACKED"
        );
    }

    private DocumentBundleProfile deserialize(IntegrationPolicy policy) {
        try {
            return integrationObjectMapper.readValue(policy.getPolicy(), DocumentBundleProfile.class);
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid document bundle profile JSON", ex);
        }
    }

    private String sanitize(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('\n', ' ')
                .replace('\r', ' ')
                .replace(',', ';')
                .trim();
    }
}
