package com.harborflow.cargo.controller;

import com.harborflow.cargo.dto.CargoOrderResponse;
import com.harborflow.cargo.dto.CreateCargoOrderRequest;
import com.harborflow.cargo.service.CargoOrderService;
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
@RequestMapping("/api/v1/orgs/{orgId}/cargo-orders")
public class CargoOrderController {
    private final CargoOrderService cargoOrderService;

    public CargoOrderController(CargoOrderService cargoOrderService) {
        this.cargoOrderService = cargoOrderService;
    }

    @PostMapping
    CargoOrderResponse create(@PathVariable UUID orgId, @Valid @RequestBody CreateCargoOrderRequest request) {
        return cargoOrderService.create(orgId, request);
    }

    @GetMapping
    List<CargoOrderResponse> list(@PathVariable UUID orgId) {
        return cargoOrderService.list(orgId);
    }
}
