package com.harborflow.documents.controller;

import com.harborflow.documents.dto.DocumentDownload;
import com.harborflow.documents.dto.DocumentResponse;
import com.harborflow.documents.service.DocumentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DocumentShareController {
    private final DocumentService documentService;

    public DocumentShareController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping("/api/v1/documents/share/{token}")
    DocumentResponse sharedDocument(@PathVariable String token) {
        return documentService.getByShareToken(token);
    }

    @GetMapping("/api/v1/documents/share/{token}/download")
    ResponseEntity<byte[]> sharedDocumentDownload(@PathVariable String token) {
        DocumentDownload download = documentService.downloadByShareToken(token);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=" + download.filename())
                .header("Content-Type", download.mediaType())
                .body(download.content());
    }
}
