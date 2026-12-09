package com.harborflow.cache;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class CacheRegistry {
    private final Map<String, Long> invalidations = new ConcurrentHashMap<>();
    private final Map<String, Long> redisWrites = new ConcurrentHashMap<>();
    private final Map<String, Long> redisHits = new ConcurrentHashMap<>();
    private final Map<String, Long> redisMisses = new ConcurrentHashMap<>();

    public void markInvalidated(String cacheName) {
        invalidations.merge(cacheName, 1L, Long::sum);
    }

    public void markRedisWrite(String cacheName) {
        redisWrites.merge(cacheName, 1L, Long::sum);
    }

    public void markRedisHit(String cacheName) {
        redisHits.merge(cacheName, 1L, Long::sum);
    }

    public void markRedisMiss(String cacheName) {
        redisMisses.merge(cacheName, 1L, Long::sum);
    }

    public Map<String, Map<String, Long>> stats() {
        return Map.of(
                "invalidations", Map.copyOf(invalidations),
                "redisWrites", Map.copyOf(redisWrites),
                "redisHits", Map.copyOf(redisHits),
                "redisMisses", Map.copyOf(redisMisses)
        );
    }
}
