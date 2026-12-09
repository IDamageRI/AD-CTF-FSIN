package com.harborflow.internal;

import com.harborflow.cargo.repository.CargoOrderRepository;
import com.harborflow.crew.repository.CrewMemberRepository;
import com.harborflow.documents.repository.DocumentRepository;
import com.harborflow.integration.repository.IntegrationPayloadRepository;
import com.harborflow.maintenance.repository.MaintenanceEventRepository;
import com.harborflow.ports.repository.PortRepository;
import com.harborflow.reports.repository.ReportExportRepository;
import com.harborflow.vessels.repository.VesselRepository;
import com.harborflow.voyages.repository.VoyageRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
public class InternalOrgSummaryController {
    private final VesselRepository vesselRepository;
    private final PortRepository portRepository;
    private final VoyageRepository voyageRepository;
    private final CargoOrderRepository cargoOrderRepository;
    private final MaintenanceEventRepository maintenanceEventRepository;
    private final CrewMemberRepository crewMemberRepository;
    private final DocumentRepository documentRepository;
    private final IntegrationPayloadRepository integrationPayloadRepository;
    private final ReportExportRepository reportExportRepository;

    public InternalOrgSummaryController(VesselRepository vesselRepository, PortRepository portRepository, VoyageRepository voyageRepository, CargoOrderRepository cargoOrderRepository, MaintenanceEventRepository maintenanceEventRepository, CrewMemberRepository crewMemberRepository, DocumentRepository documentRepository, IntegrationPayloadRepository integrationPayloadRepository, ReportExportRepository reportExportRepository) {
        this.vesselRepository = vesselRepository;
        this.portRepository = portRepository;
        this.voyageRepository = voyageRepository;
        this.cargoOrderRepository = cargoOrderRepository;
        this.maintenanceEventRepository = maintenanceEventRepository;
        this.crewMemberRepository = crewMemberRepository;
        this.documentRepository = documentRepository;
        this.integrationPayloadRepository = integrationPayloadRepository;
        this.reportExportRepository = reportExportRepository;
    }

    @GetMapping("/internal/orgs/{orgId}/summary")
    Map<String, Object> summary(@PathVariable UUID orgId) {
        return Map.of(
                "organizationId", orgId,
                "vessels", vesselRepository.countByOrganizationId(orgId),
                "ports", portRepository.countByOrganizationId(orgId),
                "voyages", voyageRepository.countByOrganizationId(orgId),
                "cargoOrders", cargoOrderRepository.countByOrganizationId(orgId),
                "maintenanceEvents", maintenanceEventRepository.countByOrganizationId(orgId),
                "crewMembers", crewMemberRepository.countByOrganizationId(orgId),
                "documents", documentRepository.countByOrganizationId(orgId),
                "integrationPayloads", integrationPayloadRepository.countByOrganizationId(orgId),
                "reportExports", reportExportRepository.countByOrganizationId(orgId)
        );
    }
}
