package com.harborflow.ports.controller;

import com.harborflow.ports.dto.CreatePortRequest;
import com.harborflow.ports.dto.PortResponse;
import com.harborflow.ports.service.PortService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orgs/{orgId}/ports")
public class PortController {
    private final PortService portService;

    public PortController(PortService portService) {
        this.portService = portService;
    }

    @PostMapping
    PortResponse create(@PathVariable UUID orgId, @Valid @RequestBody CreatePortRequest request) {
        return portService.create(orgId, request);
    }

    @GetMapping
    List<PortResponse> list(@PathVariable UUID orgId) {
        return portService.list(orgId);
    }
}
