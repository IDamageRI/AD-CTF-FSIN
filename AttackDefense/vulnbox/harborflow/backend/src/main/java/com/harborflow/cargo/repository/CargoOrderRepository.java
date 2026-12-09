package com.harborflow.cargo.repository;

import com.harborflow.cargo.entity.CargoOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CargoOrderRepository extends JpaRepository<CargoOrder, UUID> {
    List<CargoOrder> findByOrganizationId(UUID organizationId);

    List<CargoOrder> findByVoyageIdAndOrganizationId(UUID voyageId, UUID organizationId);

    Optional<CargoOrder> findByTrackingToken(String trackingToken);

    long countByOrganizationId(UUID organizationId);
}
