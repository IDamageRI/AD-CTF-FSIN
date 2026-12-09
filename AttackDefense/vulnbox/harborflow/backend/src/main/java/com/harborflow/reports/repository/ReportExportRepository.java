package com.harborflow.reports.repository;

import com.harborflow.reports.entity.ReportExport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface ReportExportRepository extends JpaRepository<ReportExport, UUID> {
    Optional<ReportExport> findByDownloadToken(String downloadToken);

    Optional<ReportExport> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<ReportExport> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    long countByOrganizationId(UUID organizationId);

    long countByStatus(String status);
}
