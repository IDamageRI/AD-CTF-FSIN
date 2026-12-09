package com.harborflow.internal;

import com.harborflow.accesslinks.repository.AccessLinkRepository;
import com.harborflow.cargo.repository.CargoOrderRepository;
import com.harborflow.reports.repository.ReportExportRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class InternalTokenController {
    private final AccessLinkRepository accessLinkRepository;
    private final CargoOrderRepository cargoOrderRepository;
    private final ReportExportRepository reportExportRepository;

    public InternalTokenController(AccessLinkRepository accessLinkRepository, CargoOrderRepository cargoOrderRepository, ReportExportRepository reportExportRepository) {
        this.accessLinkRepository = accessLinkRepository;
        this.cargoOrderRepository = cargoOrderRepository;
        this.reportExportRepository = reportExportRepository;
    }

    @GetMapping("/internal/tokens/{token}/metadata")
    Map<String, Object> metadata(@PathVariable String token) {
        return accessLinkRepository.findByToken(token)
                .map(link -> Map.<String, Object>of("type", "ACCESS_LINK", "id", link.getId(), "organizationId", link.getOrganizationId(), "status", link.getStatus()))
                .or(() -> cargoOrderRepository.findByTrackingToken(token)
                        .map(order -> Map.<String, Object>of("type", "CARGO_TRACKING", "id", order.getId(), "organizationId", order.getOrganizationId(), "status", order.getStatus())))
                .or(() -> reportExportRepository.findByDownloadToken(token)
                        .map(export -> Map.<String, Object>of("type", "REPORT_EXPORT", "id", export.getId(), "organizationId", export.getOrganizationId(), "status", export.getStatus())))
                .orElseGet(() -> Map.of("type", "UNKNOWN"));
    }
}
