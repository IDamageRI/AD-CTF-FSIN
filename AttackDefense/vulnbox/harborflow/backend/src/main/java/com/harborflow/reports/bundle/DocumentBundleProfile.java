package com.harborflow.reports.bundle;

import java.util.Locale;

public class DocumentBundleProfile {
    private String coverTemplate;
    private String manifestTemplate;
    private String attachmentProfile;
    private String evidenceLayout;

    public DocumentBundleProfile() {
    }

    public DocumentBundleProfile(String coverTemplate, String manifestTemplate, String attachmentProfile, String evidenceLayout) {
        this.coverTemplate = normalizeTemplatePath(coverTemplate);
        this.manifestTemplate = normalizeTemplatePath(manifestTemplate);
        this.attachmentProfile = normalizeTemplatePath(attachmentProfile);
        this.evidenceLayout = normalizeLayout(evidenceLayout);
    }

    public String getCoverTemplate() {
        return coverTemplate;
    }

    public void setCoverTemplate(String coverTemplate) {
        this.coverTemplate = coverTemplate;
    }

    public String getManifestTemplate() {
        return manifestTemplate;
    }

    public void setManifestTemplate(String manifestTemplate) {
        this.manifestTemplate = manifestTemplate;
    }

    public String getAttachmentProfile() {
        return attachmentProfile;
    }

    public void setAttachmentProfile(String attachmentProfile) {
        this.attachmentProfile = attachmentProfile;
    }

    public String getEvidenceLayout() {
        return evidenceLayout;
    }

    public void setEvidenceLayout(String evidenceLayout) {
        this.evidenceLayout = evidenceLayout;
    }

    public String resolvedCoverTemplate() {
        return coverTemplate == null || coverTemplate.isBlank() ? "default/cover.txt" : coverTemplate;
    }

    public String resolvedManifestTemplate() {
        return manifestTemplate == null || manifestTemplate.isBlank() ? "default/manifest.txt" : manifestTemplate;
    }

    public String resolvedAttachmentProfile() {
        return attachmentProfile == null || attachmentProfile.isBlank() ? "default/attachment.txt" : attachmentProfile;
    }

    public String resolvedEvidenceLayout() {
        return evidenceLayout == null || evidenceLayout.isBlank() ? "STACKED" : evidenceLayout.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeTemplatePath(String value) {
        if (value == null || value.isBlank()) {
            return "default/cover.txt";
        }
        String normalized = value.replace('\\', '/').trim();
        if (normalized.startsWith("/") || normalized.contains("..")) {
            throw new IllegalArgumentException("Template path must stay inside bundle template root");
        }
        if (!normalized.matches("[a-zA-Z0-9/_\\-.]+")) {
            throw new IllegalArgumentException("Template path contains unsupported characters");
        }
        if (!(normalized.endsWith(".txt") || normalized.endsWith(".tmpl") || normalized.endsWith(".md"))) {
            throw new IllegalArgumentException("Template path must point to a text template");
        }
        return normalized;
    }

    private static String normalizeLayout(String value) {
        String normalized = value == null || value.isBlank() ? "STACKED" : value.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "STACKED", "ANNEXED", "FLAT" -> normalized;
            default -> throw new IllegalArgumentException("Unsupported evidence layout: " + value);
        };
    }
}
