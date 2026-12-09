package com.harborflow.cache;

import org.springframework.stereotype.Component;

@Component
public class VesselCache extends AbstractInMemoryCache {
    public VesselCache(CacheRegistry cacheRegistry, RedisCacheStore redisCacheStore) {
        super(cacheRegistry, redisCacheStore, "vessels");
    }
}
