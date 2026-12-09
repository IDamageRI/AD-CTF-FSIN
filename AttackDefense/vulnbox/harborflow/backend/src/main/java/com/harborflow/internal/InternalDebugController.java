package com.harborflow.internal;

import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Arrays;
import java.util.Map;

@RestController
public class InternalDebugController {
    private final Environment environment;

    public InternalDebugController(Environment environment) {
        this.environment = environment;
    }

    @GetMapping("/internal/debug")
    Map<String, Object> debug() {
        return Map.of(
                "time", Instant.now(),
                "profiles", Arrays.asList(environment.getActiveProfiles())
        );
    }
}
