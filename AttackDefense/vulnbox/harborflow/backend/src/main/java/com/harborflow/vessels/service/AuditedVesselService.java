package com.harborflow.vessels.service;

import com.harborflow.vessels.dto.CreateVesselRequest;
import com.harborflow.vessels.dto.VesselResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Primary
@Service
public class AuditedVesselService implements VesselService {
    private static final Logger log = LoggerFactory.getLogger(AuditedVesselService.class);
    private final VesselService delegate;

    public AuditedVesselService(@Qualifier("vesselServiceCore") VesselService delegate) {
        this.delegate = delegate;
    }

    @Override
    public VesselResponse create(UUID orgId, CreateVesselRequest request) {
        VesselResponse response = delegate.create(orgId, request);
        log.info("audit vessel.create orgId={} vesselId={}", orgId, response.id());
        return response;
    }

    @Override
    public List<VesselResponse> list(UUID orgId) {
        return delegate.list(orgId);
    }

    @Override
    public VesselResponse get(UUID orgId, UUID vesselId) {
        return delegate.get(orgId, vesselId);
    }
}
