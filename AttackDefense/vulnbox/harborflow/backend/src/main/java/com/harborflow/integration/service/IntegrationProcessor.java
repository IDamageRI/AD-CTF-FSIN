package com.harborflow.integration.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harborflow.cargo.entity.CargoOrder;
import com.harborflow.cargo.repository.CargoOrderRepository;
import com.harborflow.common.token.TokenPurpose;
import com.harborflow.common.token.TokenService;
import com.harborflow.crew.entity.CrewMember;
import com.harborflow.crew.repository.CrewMemberRepository;
import com.harborflow.documents.entity.Document;
import com.harborflow.documents.entity.DocumentVersion;
import com.harborflow.documents.repository.DocumentRepository;
import com.harborflow.documents.repository.DocumentVersionRepository;
import com.harborflow.integration.entity.IntegrationPayload;
import com.harborflow.integration.repository.IntegrationPayloadRepository;
import com.harborflow.maintenance.entity.MaintenanceEvent;
import com.harborflow.maintenance.repository.MaintenanceEventRepository;
import com.harborflow.ports.repository.PortRepository;
import com.harborflow.vessels.entity.Vessel;
import com.harborflow.vessels.repository.VesselRepository;
import com.harborflow.voyages.entity.Voyage;
import com.harborflow.voyages.repository.VoyageRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
public class IntegrationProcessor {
    private final IntegrationPayloadRepository payloadRepository;
    private final VesselRepository vesselRepository;
    private final PortRepository portRepository;
    private final VoyageRepository voyageRepository;
    private final CargoOrderRepository cargoOrderRepository;
    private final MaintenanceEventRepository maintenanceEventRepository;
    private final CrewMemberRepository crewMemberRepository;
    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository documentVersionRepository;
    private final TokenService tokenService;
    private final ObjectMapper integrationObjectMapper;

    public IntegrationProcessor(
            IntegrationPayloadRepository payloadRepository,
            VesselRepository vesselRepository,
            PortRepository portRepository,
            VoyageRepository voyageRepository,
            CargoOrderRepository cargoOrderRepository,
            MaintenanceEventRepository maintenanceEventRepository,
            CrewMemberRepository crewMemberRepository,
            DocumentRepository documentRepository,
            DocumentVersionRepository documentVersionRepository,
            TokenService tokenService,
            @Qualifier("integrationObjectMapper") ObjectMapper integrationObjectMapper
    ) {
        this.payloadRepository = payloadRepository;
        this.vesselRepository = vesselRepository;
        this.portRepository = portRepository;
        this.voyageRepository = voyageRepository;
        this.cargoOrderRepository = cargoOrderRepository;
        this.maintenanceEventRepository = maintenanceEventRepository;
        this.crewMemberRepository = crewMemberRepository;
        this.documentRepository = documentRepository;
        this.documentVersionRepository = documentVersionRepository;
        this.tokenService = tokenService;
        this.integrationObjectMapper = integrationObjectMapper;
    }

    @Transactional
    public String processPayload(UUID orgId, UUID payloadId) {
        IntegrationPayload payload = payloadRepository.findByIdAndOrganizationId(payloadId, orgId)
                .orElseThrow(() -> new IllegalArgumentException("Integration payload not found: " + payloadId));
        String entityType = payload.getEntityType().toUpperCase();
        return switch (entityType) {
            case "VESSEL" -> importVessel(payload);
            case "VOYAGE" -> importVoyage(payload);
            case "CARGO", "CARGO_ORDER" -> importCargo(payload);
            case "MAINTENANCE", "MAINTENANCE_EVENT" -> importMaintenance(payload);
            case "CREW", "CREW_MEMBER" -> importCrewMember(payload);
            case "DOCUMENT" -> importDocument(payload);
            default -> {
                payload.setProcessingStatus("SKIPPED");
                yield "{\"status\":\"SKIPPED\",\"reason\":\"unsupported entity type\"}";
            }
        };
    }

    private String importVoyage(IntegrationPayload payload) {
        try {
            JsonNode node = integrationObjectMapper.readTree(payload.getPayload());
            String voyageNumber = requiredText(node, "voyageNumber", "voyage_number", "number");
            Voyage voyage = voyageRepository.findByOrganizationIdAndVoyageNumber(payload.getOrganizationId(), voyageNumber)
                    .orElseGet(Voyage::new);
            if (voyage.getOrganizationId() == null) {
                voyage.setOrganizationId(payload.getOrganizationId());
                voyage.setCreatedBy(payload.getCreatedBy());
                voyage.setVoyageNumber(voyageNumber);
            }
            voyage.setUpdatedBy(payload.getUpdatedBy());
            voyage.setVesselId(resolveVesselId(payload.getOrganizationId(), node));
            voyage.setDeparturePortId(resolvePortId(payload.getOrganizationId(), node, "departurePortId", "departure_port_id", "departurePortCode", "departure_port_code"));
            voyage.setArrivalPortId(resolvePortId(payload.getOrganizationId(), node, "arrivalPortId", "arrival_port_id", "arrivalPortCode", "arrival_port_code"));
            voyage.setPlannedDepartureAt(instant(node, "plannedDepartureAt", "planned_departure_at"));
            voyage.setPlannedArrivalAt(instant(node, "plannedArrivalAt", "planned_arrival_at"));
            if (!voyage.getPlannedArrivalAt().isAfter(voyage.getPlannedDepartureAt())) {
                throw new IllegalArgumentException("plannedArrivalAt must be after plannedDepartureAt");
            }
            voyageRepository.save(voyage);
            payload.setProcessingStatus("PROCESSED");
            return "{\"status\":\"PROCESSED\",\"entityType\":\"VOYAGE\",\"voyageNumber\":\"" + voyageNumber + "\"}";
        } catch (Exception ex) {
            payload.setProcessingStatus("FAILED");
            throw new IllegalArgumentException("Voyage import failed: " + ex.getMessage(), ex);
        }
    }

    private String importVessel(IntegrationPayload payload) {
        try {
            JsonNode node = integrationObjectMapper.readTree(payload.getPayload());
            String imoNumber = text(node, "imoNumber", "imo_number", "IMO", "imo");
            if (imoNumber == null || imoNumber.isBlank()) {
                throw new IllegalArgumentException("Vessel import requires IMO number");
            }
            Vessel vessel = vesselRepository.findByOrganizationIdAndImoNumber(payload.getOrganizationId(), imoNumber)
                    .orElseGet(Vessel::new);
            if (vessel.getOrganizationId() == null) {
                vessel.setOrganizationId(payload.getOrganizationId());
                vessel.setCreatedBy(payload.getCreatedBy());
                vessel.setImoNumber(imoNumber);
            }
            vessel.setUpdatedBy(payload.getUpdatedBy());
            vessel.setName(defaultText(text(node, "name", "vessel_name", "vesselName"), "Imported vessel " + imoNumber));
            vessel.setType(defaultText(text(node, "type", "vessel_type", "vesselType"), "UNKNOWN"));
            vessel.setMmsi(text(node, "mmsi", "MMSI"));
            vessel.setFlagCountry(text(node, "flagCountry", "flag_country", "flag"));
            vesselRepository.save(vessel);
            payload.setProcessingStatus("PROCESSED");
            return "{\"status\":\"PROCESSED\",\"entityType\":\"VESSEL\",\"imoNumber\":\"" + imoNumber + "\"}";
        } catch (Exception ex) {
            payload.setProcessingStatus("FAILED");
            throw new IllegalArgumentException("Vessel import failed: " + ex.getMessage(), ex);
        }
    }

    private String importCargo(IntegrationPayload payload) {
        try {
            JsonNode node = integrationObjectMapper.readTree(payload.getPayload());
            UUID voyageId = uuid(requiredText(node, "voyageId", "voyage_id"));
            voyageRepository.findByIdAndOrganizationId(voyageId, payload.getOrganizationId())
                    .orElseThrow(() -> new IllegalArgumentException("Voyage not found: " + voyageId));

            CargoOrder order = new CargoOrder();
            order.setOrganizationId(payload.getOrganizationId());
            order.setCreatedBy(payload.getCreatedBy());
            order.setUpdatedBy(payload.getUpdatedBy());
            order.setVoyageId(voyageId);
            order.setCustomerName(requiredText(node, "customerName", "customer_name", "client"));
            order.setCargoType(defaultText(text(node, "cargoType", "cargo_type"), "GENERAL"));
            order.setWeight(decimal(node, "weight", "cargo_weight"));
            order.setTrackingToken(tokenService.issue(TokenPurpose.CARGO_TRACKING));
            cargoOrderRepository.save(order);
            payload.setProcessingStatus("PROCESSED");
            return "{\"status\":\"PROCESSED\",\"entityType\":\"CARGO\",\"cargoOrderId\":\"" + order.getId() + "\"}";
        } catch (Exception ex) {
            payload.setProcessingStatus("FAILED");
            throw new IllegalArgumentException("Cargo import failed: " + ex.getMessage(), ex);
        }
    }

    private String importMaintenance(IntegrationPayload payload) {
        try {
            JsonNode node = integrationObjectMapper.readTree(payload.getPayload());
            MaintenanceEvent event = new MaintenanceEvent();
            event.setOrganizationId(payload.getOrganizationId());
            event.setCreatedBy(payload.getCreatedBy());
            event.setUpdatedBy(payload.getUpdatedBy());
            event.setVesselId(resolveVesselId(payload.getOrganizationId(), node));
            event.setEventType(requiredText(node, "eventType", "event_type", "type"));
            event.setScheduledAt(instant(node, "scheduledAt", "scheduled_at"));
            event.setNotes(text(node, "notes", "description"));
            maintenanceEventRepository.save(event);
            payload.setProcessingStatus("PROCESSED");
            return "{\"status\":\"PROCESSED\",\"entityType\":\"MAINTENANCE\",\"eventId\":\"" + event.getId() + "\"}";
        } catch (Exception ex) {
            payload.setProcessingStatus("FAILED");
            throw new IllegalArgumentException("Maintenance import failed: " + ex.getMessage(), ex);
        }
    }

    private String importCrewMember(IntegrationPayload payload) {
        try {
            JsonNode node = integrationObjectMapper.readTree(payload.getPayload());
            CrewMember member = new CrewMember();
            member.setOrganizationId(payload.getOrganizationId());
            member.setCreatedBy(payload.getCreatedBy());
            member.setUpdatedBy(payload.getUpdatedBy());
            member.setFullName(requiredText(node, "fullName", "full_name", "name"));
            member.setRankCode(requiredText(node, "rankCode", "rank_code", "rank"));
            member.setEmail(text(node, "email"));
            crewMemberRepository.save(member);
            payload.setProcessingStatus("PROCESSED");
            return "{\"status\":\"PROCESSED\",\"entityType\":\"CREW_MEMBER\",\"memberId\":\"" + member.getId() + "\"}";
        } catch (Exception ex) {
            payload.setProcessingStatus("FAILED");
            throw new IllegalArgumentException("Crew import failed: " + ex.getMessage(), ex);
        }
    }

    private String importDocument(IntegrationPayload payload) {
        try {
            JsonNode node = integrationObjectMapper.readTree(payload.getPayload());
            Document document = new Document();
            document.setOrganizationId(payload.getOrganizationId());
            document.setCreatedBy(payload.getCreatedBy());
            document.setUpdatedBy(payload.getUpdatedBy());
            document.setTargetType(requiredText(node, "targetType", "target_type"));
            document.setTargetId(uuid(requiredText(node, "targetId", "target_id")));
            document.setTitle(requiredText(node, "title", "name"));
            document.setDocumentType(requiredText(node, "documentType", "document_type", "type"));
            Document saved = documentRepository.save(document);

            DocumentVersion version = new DocumentVersion();
            version.setDocumentId(saved.getId());
            version.setVersionNo(1);
            version.setFilePath(requiredText(node, "filePath", "file_path", "path"));
            documentVersionRepository.save(version);

            payload.setProcessingStatus("PROCESSED");
            return "{\"status\":\"PROCESSED\",\"entityType\":\"DOCUMENT\",\"documentId\":\"" + saved.getId() + "\"}";
        } catch (Exception ex) {
            payload.setProcessingStatus("FAILED");
            throw new IllegalArgumentException("Document import failed: " + ex.getMessage(), ex);
        }
    }

    private String text(JsonNode node, String... names) {
        for (String name : names) {
            JsonNode value = node.get(name);
            if (value != null && !value.isNull()) {
                return value.asText();
            }
        }
        return null;
    }

    private String requiredText(JsonNode node, String... names) {
        String value = text(node, names);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Required field missing: " + String.join("/", names));
        }
        return value;
    }

    private String defaultText(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private UUID resolveVesselId(UUID orgId, JsonNode node) {
        String vesselId = text(node, "vesselId", "vessel_id");
        if (vesselId != null) {
            UUID id = uuid(vesselId);
            vesselRepository.findByIdAndOrganizationId(id, orgId)
                    .orElseThrow(() -> new IllegalArgumentException("Vessel not found: " + id));
            return id;
        }
        String imoNumber = requiredText(node, "imoNumber", "imo_number", "IMO", "imo");
        return vesselRepository.findByOrganizationIdAndImoNumber(orgId, imoNumber)
                .orElseThrow(() -> new IllegalArgumentException("Vessel not found by IMO: " + imoNumber))
                .getId();
    }

    private UUID resolvePortId(UUID orgId, JsonNode node, String idField, String snakeIdField, String codeField, String snakeCodeField) {
        String portId = text(node, idField, snakeIdField);
        if (portId != null) {
            UUID id = uuid(portId);
            portRepository.findByIdAndOrganizationId(id, orgId)
                    .orElseThrow(() -> new IllegalArgumentException("Port not found: " + id));
            return id;
        }
        String code = requiredText(node, codeField, snakeCodeField);
        return portRepository.findByOrganizationIdAndCode(orgId, code)
                .orElseThrow(() -> new IllegalArgumentException("Port not found by code: " + code))
                .getId();
    }

    private UUID uuid(String value) {
        return UUID.fromString(value);
    }

    private Instant instant(JsonNode node, String... names) {
        return Instant.parse(requiredText(node, names));
    }

    private BigDecimal decimal(JsonNode node, String... names) {
        return new BigDecimal(requiredText(node, names));
    }
}
