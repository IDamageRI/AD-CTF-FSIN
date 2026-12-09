package com.harborflow.documents.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.UUID;

@Component
public class DocumentStorage {
    private final Path root;

    public DocumentStorage(@Value("${harborflow.storage.root}") String root) {
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    public String saveBase64(UUID organizationId, UUID documentId, int versionNo, String contentBase64) {
        try {
            return saveBytes(organizationId, documentId, versionNo, "bin", Base64.getDecoder().decode(contentBase64));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid base64 document content", ex);
        }
    }

    public String saveBytes(UUID organizationId, UUID documentId, int versionNo, String extension, byte[] bytes) {
        try {
            String safeExtension = extension == null || extension.isBlank() ? "bin" : extension.replaceAll("[^a-zA-Z0-9]", "");
            Path path = root.resolve("documents")
                    .resolve(organizationId.toString())
                    .resolve(documentId.toString())
                    .resolve("v" + versionNo + "." + safeExtension)
                    .normalize();
            if (!path.startsWith(root)) {
                throw new IllegalArgumentException("Document path escapes storage root");
            }
            Files.createDirectories(path.getParent());
            Files.write(path, bytes);
            return path.toString();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not store document", ex);
        }
    }

    public byte[] read(String filePath) {
        try {
            Path path = Path.of(filePath).toAbsolutePath().normalize();
            if (!path.startsWith(root)) {
                throw new IllegalArgumentException("Document path escapes storage root");
            }
            return Files.readAllBytes(path);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read document", ex);
        }
    }
}
