package com.harborflow.reports.storage;

import com.harborflow.reports.entity.ReportExport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
public class ReportStorage {
    private final Path root;

    public ReportStorage(@Value("${harborflow.storage.root}") String root) {
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    public String save(ReportExport export, String extension, byte[] content) {
        try {
            String safeExtension = extension == null || extension.isBlank() ? "txt" : extension.replaceAll("[^a-zA-Z0-9]", "");
            Path path = root.resolve("reports").resolve(export.getOrganizationId().toString()).resolve(export.getId() + "." + safeExtension).normalize();
            if (!path.startsWith(root)) {
                throw new IllegalArgumentException("Report path escapes storage root");
            }
            Files.createDirectories(path.getParent());
            Files.write(path, content);
            return path.toString();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not store report export", ex);
        }
    }

    public byte[] read(String filePath) {
        try {
            Path path = Path.of(filePath).toAbsolutePath().normalize();
            if (!path.startsWith(root)) {
                throw new IllegalArgumentException("Report path escapes storage root");
            }
            return Files.readAllBytes(path);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read report export", ex);
        }
    }
}
