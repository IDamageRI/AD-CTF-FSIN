package com.harborflow.cache;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.time.Duration;

abstract class AbstractInMemoryCache {
    private final CacheRegistry cacheRegistry;
    private final String cacheName;
    private final RedisCacheStore redisCacheStore;
    private final Map<String, Object> values = new ConcurrentHashMap<>();

    protected AbstractInMemoryCache(CacheRegistry cacheRegistry, RedisCacheStore redisCacheStore, String cacheName) {
        this.cacheRegistry = cacheRegistry;
        this.redisCacheStore = redisCacheStore;
        this.cacheName = cacheName;
    }

    public void put(String key, Object value) {
        if (redisCacheStore.available()) {
            redisCacheStore.put(cacheName, key, String.valueOf(value), Duration.ofHours(6));
            cacheRegistry.markRedisWrite(cacheName);
        } else {
            values.put(key, value);
        }
    }

    public Optional<Object> get(String key) {
        if (redisCacheStore.available()) {
            Optional<String> value = redisCacheStore.get(cacheName, key);
            value.ifPresent(ignored -> cacheRegistry.markRedisHit(cacheName));
            if (value.isEmpty()) {
                cacheRegistry.markRedisMiss(cacheName);
            }
            return value.map(Object.class::cast);
        }
        return Optional.ofNullable(values.get(key));
    }

    public void invalidate(String key) {
        if (redisCacheStore.available()) {
            redisCacheStore.evict(cacheName, key);
        } else {
            values.remove(key);
        }
        cacheRegistry.markInvalidated(cacheName);
    }

    public void clear() {
        if (redisCacheStore.available()) {
            redisCacheStore.clear(cacheName);
        } else {
            values.clear();
        }
        cacheRegistry.markInvalidated(cacheName);
    }

    public int size() {
        if (redisCacheStore.available()) {
            return -1;
        }
        return values.size();
    }
}
