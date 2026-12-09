package com.harborflow.reports.bundle;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

@Component
public class BundleTemplateStorage {
    private final Path templateRoot;

    public BundleTemplateStorage(@Value("${harborflow.storage.root}") String storageRoot) {
        this.templateRoot = Path.of(storageRoot).toAbsolutePath().normalize().resolve("bundle-templates");
        initializeDefaults();
    }

    public String readTemplatePreview(String relativeTemplatePath) {
        try {
            Path path = templateRoot.resolve(relativeTemplatePath).normalize();
            byte[] bytes = Files.readAllBytes(path);
            return renderPreview(bytes);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read bundle template: " + relativeTemplatePath, ex);
        }
    }

    private void initializeDefaults() {
        try {
            Files.createDirectories(templateRoot.resolve("default"));
            writeDefault("default/cover.txt", """
                    HarborFlow bundle cover
                    Package: certificate annex
                    """);
            writeDefault("default/manifest.txt", """
                    Attachment manifest
                    - certificate summary
                    - vessel evidence
                    """);
            writeDefault("default/attachment.txt", """
                    Attachment profile
                    profile=default-certificate
                    checksum=auto
                    """);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize bundle templates", ex);
        }
    }

    private void writeDefault(String relativePath, String content) throws IOException {
        Path path = templateRoot.resolve(relativePath).normalize();
        if (Files.exists(path)) {
            return;
        }
        Files.createDirectories(path.getParent());
        Files.writeString(path, content, StandardCharsets.UTF_8);
    }

    private String renderPreview(byte[] bytes) {
        if (bytes.length == 0) {
            return "";
        }
        boolean printable = true;
        int textLength = Math.min(bytes.length, 768);
        for (int i = 0; i < textLength; i++) {
            int value = bytes[i] & 0xff;
            if (value == '\n' || value == '\r' || value == '\t') {
                continue;
            }
            if (value < 32 || value > 126) {
                printable = false;
                break;
            }
        }
        if (printable) {
            return new String(bytes, 0, textLength, StandardCharsets.UTF_8);
        }
        return Base64.getEncoder().encodeToString(bytes.length > 768 ? java.util.Arrays.copyOf(bytes, 768) : bytes);
    }
}
