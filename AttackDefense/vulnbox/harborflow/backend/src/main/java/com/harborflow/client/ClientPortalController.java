package com.harborflow.client;

import com.harborflow.accesslinks.dto.AccessLinkResponse;
import com.harborflow.accesslinks.service.AccessLinkService;
import com.harborflow.cargo.dto.CargoOrderResponse;
import com.harborflow.cargo.service.CargoOrderService;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.documents.dto.DocumentDownload;
import com.harborflow.documents.dto.DocumentResponse;
import com.harborflow.documents.service.DocumentService;
import com.harborflow.voyages.dto.VoyageResponse;
import com.harborflow.voyages.entity.Voyage;
import com.harborflow.voyages.repository.VoyageRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ClientPortalController {
    private final CargoOrderService cargoOrderService;
    private final AccessLinkService accessLinkService;
    private final VoyageRepository voyageRepository;
    private final DocumentService documentService;

    public ClientPortalController(CargoOrderService cargoOrderService, AccessLinkService accessLinkService, VoyageRepository voyageRepository, DocumentService documentService) {
        this.cargoOrderService = cargoOrderService;
        this.accessLinkService = accessLinkService;
        this.voyageRepository = voyageRepository;
        this.documentService = documentService;
    }

    @GetMapping("/api/v1/client/cargo/{trackingToken}")
    CargoOrderResponse cargo(@PathVariable String trackingToken) {
        return cargoOrderService.getByTrackingToken(trackingToken);
    }

    @GetMapping("/api/v1/client/voyages/{trackingToken}")
    VoyageResponse voyage(@PathVariable String trackingToken) {
        AccessLinkResponse link = accessLinkService.redeem(trackingToken);
        if (!"VOYAGE".equalsIgnoreCase(link.targetType())) {
            throw new IllegalArgumentException("Tracking token does not target a voyage");
        }
        Voyage voyage = voyageRepository.findByIdAndOrganizationId(link.targetId(), link.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Voyage not found: " + link.targetId()));
        return new VoyageResponse(voyage.getId(), voyage.getOrganizationId(), voyage.getVesselId(), voyage.getDeparturePortId(), voyage.getArrivalPortId(), voyage.getVoyageNumber(), voyage.getPlannedDepartureAt(), voyage.getPlannedArrivalAt(), voyage.getStatus());
    }

    @GetMapping("/api/v1/client/documents/{shareToken}")
    DocumentResponse document(@PathVariable String shareToken) {
        return documentService.getByShareToken(shareToken);
    }

    @GetMapping("/api/v1/client/documents/{shareToken}/download")
    ResponseEntity<byte[]> documentDownload(@PathVariable String shareToken) {
        DocumentDownload download = documentService.downloadByShareToken(shareToken);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=" + download.filename())
                .header("Content-Type", download.mediaType())
                .body(download.content());
    }
}
