package com.harborflow.auth.controller;

import com.harborflow.auth.dto.AuthResponse;
import com.harborflow.auth.dto.SsoExchangeRequest;
import com.harborflow.auth.sso.PartnerAssertionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class SsoController {
    private final PartnerAssertionService partnerAssertionService;

    public SsoController(PartnerAssertionService partnerAssertionService) {
        this.partnerAssertionService = partnerAssertionService;
    }

    @GetMapping("/.well-known/jwks.json")
    Map<String, Object> jwks() {
        return partnerAssertionService.jwks();
    }

    @PostMapping("/api/v1/auth/sso/exchange")
    AuthResponse exchange(@Valid @RequestBody SsoExchangeRequest request) {
        return partnerAssertionService.exchange(request.partnerAssertion());
    }
}
