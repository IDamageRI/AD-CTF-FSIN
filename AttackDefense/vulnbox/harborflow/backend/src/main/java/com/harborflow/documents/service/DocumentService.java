package com.harborflow.documents.service;

import com.harborflow.accesslinks.dto.AccessLinkResponse;
import com.harborflow.accesslinks.dto.CreateAccessLinkRequest;
import com.harborflow.accesslinks.service.AccessLinkService;
import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresDocumentAccess;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.documents.dto.CreateDocumentRequest;
import com.harborflow.documents.dto.DocumentDownload;
import com.harborflow.documents.dto.DocumentResponse;
import com.harborflow.documents.dto.ShareDocumentRequest;
import com.harborflow.documents.entity.Document;
import com.harborflow.documents.entity.DocumentAccessGrant;
import com.harborflow.documents.entity.DocumentShareEvent;
import com.harborflow.documents.entity.DocumentVersion;
import com.harborflow.documents.repository.DocumentAccessGrantRepository;
import com.harborflow.documents.repository.DocumentRepository;
import com.harborflow.documents.repository.DocumentShareEventRepository;
import com.harborflow.documents.repository.DocumentVersionRepository;
import com.harborflow.documents.storage.DocumentStorage;
import com.harborflow.jobs.JobService;
import com.harborflow.jobs.JobType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DocumentService {
    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository versionRepository;
    private final DocumentAccessGrantRepository grantRepository;
    private final DocumentShareEventRepository shareEventRepository;
    private final AccessLinkService accessLinkService;
    private final PermissionService permissionService;
    private final DocumentStorage documentStorage;
    private final JobService jobService;

    public DocumentService(
            DocumentRepository documentRepository,
            DocumentVersionRepository versionRepository,
            DocumentAccessGrantRepository grantRepository,
            DocumentShareEventRepository shareEventRepository,
            AccessLinkService accessLinkService,
            PermissionService permissionService,
            DocumentStorage documentStorage,
            JobService jobService
    ) {
        this.documentRepository = documentRepository;
        this.versionRepository = versionRepository;
        this.grantRepository = grantRepository;
        this.shareEventRepository = shareEventRepository;
        this.accessLinkService = accessLinkService;
        this.permissionService = permissionService;
        this.documentStorage = documentStorage;
        this.jobService = jobService;
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "INSPECTOR", "CREW_MANAGER"})
    public DocumentResponse create(UUID orgId, CreateDocumentRequest request) {
        Document document = new Document();
        document.setOrganizationId(orgId);
        document.setCreatedBy(permissionService.currentUserId());
        document.setUpdatedBy(permissionService.currentUserId());
        document.setTargetType(request.targetType());
        document.setTargetId(request.targetId());
        document.setTitle(request.title());
        document.setDocumentType(request.documentType());
        Document saved = documentRepository.save(document);

        DocumentVersion version = new DocumentVersion();
        version.setDocumentId(saved.getId());
        version.setVersionNo(1);
        String filePath = request.contentBase64() == null || request.contentBase64().isBlank()
                ? request.filePath()
                : documentStorage.saveBase64(orgId, saved.getId(), 1, request.contentBase64());
        version.setFilePath(filePath);
        versionRepository.save(version);
        enqueueDocumentProcessing(saved.getOrganizationId(), saved.getId(), version.getVersionNo());

        return toResponse(saved, version);
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "INSPECTOR", "CREW_MANAGER"})
    public DocumentResponse upload(UUID orgId, String targetType, UUID targetId, String title, String documentType, MultipartFile file) {
        try {
            Document document = new Document();
            document.setOrganizationId(orgId);
            document.setCreatedBy(permissionService.currentUserId());
            document.setUpdatedBy(permissionService.currentUserId());
            document.setTargetType(targetType);
            document.setTargetId(targetId);
            document.setTitle(title);
            document.setDocumentType(documentType);
            Document saved = documentRepository.save(document);

            String extension = extension(file.getOriginalFilename());
            String filePath = documentStorage.saveBytes(orgId, saved.getId(), 1, extension, file.getBytes());
            DocumentVersion version = new DocumentVersion();
            version.setDocumentId(saved.getId());
            version.setVersionNo(1);
            version.setFilePath(filePath);
            versionRepository.save(version);
            enqueueDocumentProcessing(saved.getOrganizationId(), saved.getId(), version.getVersionNo());
            return toResponse(saved, version);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not upload document", ex);
        }
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "INSPECTOR", "CREW_MANAGER", "VIEWER"})
    public List<DocumentResponse> list(UUID orgId) {
        return documentRepository.findByOrganizationId(orgId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    @RequiresDocumentAccess
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "INSPECTOR", "CREW_MANAGER", "VIEWER"})
    public DocumentResponse get(UUID orgId, UUID documentId) {
        Document document = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + documentId));
        return toResponse(document);
    }

    @Transactional
    @RequiresDocumentAccess
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "INSPECTOR", "CREW_MANAGER"})
    public AccessLinkResponse share(UUID orgId, UUID documentId, ShareDocumentRequest request) {
        documentRepository.findByIdAndOrganizationId(documentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + documentId));
        AccessLinkResponse link = accessLinkService.create(orgId, new CreateAccessLinkRequest("DOCUMENT", documentId, "DOCUMENT_SHARE", request.expiresAt(), request.maxUses()));

        DocumentAccessGrant grant = new DocumentAccessGrant();
        grant.setOrganizationId(orgId);
        grant.setDocumentId(documentId);
        grant.setGrantType("SHARE_LINK");
        grantRepository.save(grant);

        DocumentShareEvent event = new DocumentShareEvent();
        event.setOrganizationId(orgId);
        event.setDocumentId(documentId);
        event.setAccessLinkId(link.id());
        event.setEventType("SHARE_LINK_CREATED");
        shareEventRepository.save(event);
        return link;
    }

    @Transactional
    public DocumentResponse getByShareToken(String token) {
        AccessLinkResponse link = accessLinkService.redeem(token);
        Document document = resolveSharedDocument(link, "SHARE_LINK_REDEEMED");
        return toResponse(document);
    }

    @Transactional(readOnly = true)
    @RequiresDocumentAccess
    @RequiresOrgRole({"ORG_ADMIN", "FLEET_MANAGER", "INSPECTOR", "CREW_MANAGER", "VIEWER"})
    public DocumentDownload download(UUID orgId, UUID documentId) {
        Document document = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + documentId));
        return toDownload(document);
    }

    @Transactional
    public DocumentDownload downloadByShareToken(String token) {
        AccessLinkResponse link = accessLinkService.redeem(token);
        Document document = resolveSharedDocument(link, "SHARE_LINK_DOWNLOADED");
        return toDownload(document);
    }

    private DocumentResponse toResponse(Document document) {
        DocumentVersion version = versionRepository.findFirstByDocumentIdOrderByVersionNoDesc(document.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Document version not found: " + document.getId()));
        return toResponse(document, version);
    }

    private DocumentResponse toResponse(Document document, DocumentVersion version) {
        return new DocumentResponse(document.getId(), document.getOrganizationId(), document.getTargetType(), document.getTargetId(), document.getTitle(), document.getDocumentType(), document.getStatus(), version.getVersionNo(), version.getFilePath());
    }

    private DocumentDownload toDownload(Document document) {
        DocumentVersion version = versionRepository.findFirstByDocumentIdOrderByVersionNoDesc(document.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Document version not found: " + document.getId()));
        String filename = buildFilename(document, version);
        String mediaType = resolveMediaType(version.getFilePath());
        return new DocumentDownload(filename, mediaType, documentStorage.read(version.getFilePath()));
    }

    private Document resolveSharedDocument(AccessLinkResponse link, String eventType) {
        if (!"DOCUMENT".equalsIgnoreCase(link.targetType())) {
            throw new IllegalArgumentException("Share token does not target a document");
        }

        DocumentShareEvent event = new DocumentShareEvent();
        event.setOrganizationId(link.organizationId());
        event.setDocumentId(link.targetId());
        event.setAccessLinkId(link.id());
        event.setEventType(eventType);
        shareEventRepository.save(event);

        return documentRepository.findByIdAndOrganizationId(link.targetId(), link.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + link.targetId()));
    }

    private String buildFilename(Document document, DocumentVersion version) {
        String safeTitle = document.getTitle() == null || document.getTitle().isBlank()
                ? "document-" + document.getId()
                : document.getTitle().replaceAll("[^a-zA-Z0-9._-]+", "_");
        String extension = extension(version.getFilePath());
        if (safeTitle.toLowerCase(Locale.ROOT).endsWith("." + extension.toLowerCase(Locale.ROOT))) {
            return safeTitle;
        }
        return safeTitle + "." + extension;
    }

    private String resolveMediaType(String filePath) {
        String extension = extension(filePath).toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "pdf" -> "application/pdf";
            case "txt" -> "text/plain";
            case "csv" -> "text/csv";
            case "json" -> "application/json";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            default -> "application/octet-stream";
        };
    }

    private String extension(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "bin";
        }
        return filename.substring(filename.lastIndexOf('.') + 1);
    }

    private void enqueueDocumentProcessing(UUID orgId, UUID documentId, int versionNo) {
        jobService.enqueue(
                orgId,
                JobType.PROCESS_DOCUMENT,
                "{\"documentId\":\"" + documentId + "\",\"versionNo\":" + versionNo + "}"
        );
    }
}
