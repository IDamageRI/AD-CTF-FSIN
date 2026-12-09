package com.harborflow.documents.controller;

import com.harborflow.accesslinks.dto.AccessLinkResponse;
import com.harborflow.documents.dto.CreateDocumentRequest;
import com.harborflow.documents.dto.DocumentDownload;
import com.harborflow.documents.dto.DocumentResponse;
import com.harborflow.documents.dto.ShareDocumentRequest;
import com.harborflow.documents.service.DocumentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orgs/{orgId}/documents")
public class DocumentController {
    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping
    DocumentResponse create(@PathVariable UUID orgId, @Valid @RequestBody CreateDocumentRequest request) {
        return documentService.create(orgId, request);
    }

    @PostMapping(path = "/upload", consumes = "multipart/form-data")
    DocumentResponse upload(
            @PathVariable UUID orgId,
            @RequestParam String targetType,
            @RequestParam UUID targetId,
            @RequestParam String title,
            @RequestParam String documentType,
            @RequestParam MultipartFile file
    ) {
        return documentService.upload(orgId, targetType, targetId, title, documentType, file);
    }

    @GetMapping
    List<DocumentResponse> list(@PathVariable UUID orgId) {
        return documentService.list(orgId);
    }

    @GetMapping("/{documentId}")
    DocumentResponse get(@PathVariable UUID orgId, @PathVariable UUID documentId) {
        return documentService.get(orgId, documentId);
    }

    @GetMapping("/{documentId}/download")
    ResponseEntity<byte[]> download(@PathVariable UUID orgId, @PathVariable UUID documentId) {
        DocumentDownload download = documentService.download(orgId, documentId);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=" + download.filename())
                .header("Content-Type", download.mediaType())
                .body(download.content());
    }

    @PostMapping("/{documentId}/share")
    AccessLinkResponse share(@PathVariable UUID orgId, @PathVariable UUID documentId, @Valid @RequestBody ShareDocumentRequest request) {
        return documentService.share(orgId, documentId, request);
    }
}
