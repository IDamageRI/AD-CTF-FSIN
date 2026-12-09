package com.harborflow.cargo.service;

import com.harborflow.authorization.PermissionService;
import com.harborflow.authorization.RequiresOrgRole;
import com.harborflow.cargo.dto.CargoOrderResponse;
import com.harborflow.cargo.dto.CreateCargoOrderRequest;
import com.harborflow.cargo.entity.CargoOrder;
import com.harborflow.cargo.repository.CargoOrderRepository;
import com.harborflow.common.domain.valueobject.CargoWeight;
import com.harborflow.common.exception.ResourceNotFoundException;
import com.harborflow.common.token.TokenPurpose;
import com.harborflow.common.token.TokenService;
import com.harborflow.vessels.entity.Vessel;
import com.harborflow.vessels.repository.VesselRepository;
import com.harborflow.voyages.entity.Voyage;
import com.harborflow.voyages.repository.VoyageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class CargoOrderService {
    private final CargoOrderRepository cargoOrderRepository;
    private final VoyageRepository voyageRepository;
    private final VesselRepository vesselRepository;
    private final TokenService tokenService;
    private final PermissionService permissionService;

    public CargoOrderService(CargoOrderRepository cargoOrderRepository, VoyageRepository voyageRepository, VesselRepository vesselRepository, TokenService tokenService, PermissionService permissionService) {
        this.cargoOrderRepository = cargoOrderRepository;
        this.voyageRepository = voyageRepository;
        this.vesselRepository = vesselRepository;
        this.tokenService = tokenService;
        this.permissionService = permissionService;
    }

    @Transactional
    @RequiresOrgRole({"ORG_ADMIN", "VOYAGE_PLANNER", "CARGO_CLIENT"})
    public CargoOrderResponse create(UUID orgId, CreateCargoOrderRequest request) {
        new CargoWeight(request.weight());
        Voyage voyage = voyageRepository.findByIdAndOrganizationId(request.voyageId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Voyage not found: " + request.voyageId()));
        Vessel vessel = vesselRepository.findByIdAndOrganizationId(voyage.getVesselId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vessel not found: " + voyage.getVesselId()));
        validateVesselCargoCapacity(orgId, request, vessel);
        CargoOrder order = new CargoOrder();
        order.setOrganizationId(orgId);
        order.setCreatedBy(permissionService.currentUserId());
        order.setUpdatedBy(permissionService.currentUserId());
        order.setVoyageId(request.voyageId());
        order.setCustomerName(request.customerName());
        order.setCargoType(request.cargoType());
        order.setWeight(request.weight());
        order.setVolume(request.volume());
        order.setQuotedPrice(request.quotedPrice());
        order.setCurrency(request.currency() == null || request.currency().isBlank() ? "USD" : request.currency().toUpperCase());
        order.setHazardousClass(request.hazardousClass());
        order.setTrackingToken(tokenService.issue(TokenPurpose.CARGO_TRACKING));
        return toResponse(cargoOrderRepository.save(order));
    }

    @Transactional(readOnly = true)
    @RequiresOrgRole({"ORG_ADMIN", "VOYAGE_PLANNER", "CARGO_CLIENT", "VIEWER"})
    public List<CargoOrderResponse> list(UUID orgId) {
        return cargoOrderRepository.findByOrganizationId(orgId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public CargoOrderResponse getByTrackingToken(String trackingToken) {
        return cargoOrderRepository.findByTrackingToken(trackingToken)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Cargo tracking token not found"));
    }

    private CargoOrderResponse toResponse(CargoOrder order) {
        return new CargoOrderResponse(order.getId(), order.getOrganizationId(), order.getVoyageId(), order.getCustomerName(), order.getCargoType(), order.getWeight(), order.getVolume(), order.getQuotedPrice(), order.getCurrency(), order.getHazardousClass(), order.getStatus(), order.getTrackingToken());
    }

    private void validateVesselCargoCapacity(UUID orgId, CreateCargoOrderRequest request, Vessel vessel) {
        BigDecimal capacity = vessel.getCargoCapacity() != null ? vessel.getCargoCapacity() : vessel.getDeadweight();
        if (capacity == null) {
            return;
        }
        BigDecimal booked = cargoOrderRepository.findByVoyageIdAndOrganizationId(request.voyageId(), orgId).stream()
                .map(CargoOrder::getWeight)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (booked.add(request.weight()).compareTo(capacity) > 0) {
            throw new IllegalArgumentException("Cargo weight exceeds vessel capacity");
        }
    }
}
