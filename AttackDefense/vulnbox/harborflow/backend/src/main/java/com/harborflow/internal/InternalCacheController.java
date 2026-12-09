package com.harborflow.internal;

import com.harborflow.cache.CacheRegistry;
import com.harborflow.cache.RedisCacheStore;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/internal/cache")
public class InternalCacheController {
    private final CacheRegistry cacheRegistry;
    private final RedisCacheStore redisCacheStore;

    public InternalCacheController(CacheRegistry cacheRegistry, RedisCacheStore redisCacheStore) {
        this.cacheRegistry = cacheRegistry;
        this.redisCacheStore = redisCacheStore;
    }

    @GetMapping("/stats")
    Map<String, Object> stats() {
        return Map.of("invalidations", cacheRegistry.stats(), "redisAvailable", redisCacheStore.available());
    }
}
