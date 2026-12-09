package com.harborflow.vessels.service;

import com.harborflow.vessels.dto.CreateVesselRequest;
import com.harborflow.vessels.dto.VesselResponse;

import java.util.List;
import java.util.UUID;

public interface VesselService {
    VesselResponse create(UUID orgId, CreateVesselRequest request);

    List<VesselResponse> list(UUID orgId);

    VesselResponse get(UUID orgId, UUID vesselId);
}
