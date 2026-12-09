package com.harborflow.cache;

import org.springframework.stereotype.Component;

@Component
public class VoyageCache extends AbstractInMemoryCache {
    public VoyageCache(CacheRegistry cacheRegistry, RedisCacheStore redisCacheStore) {
        super(cacheRegistry, redisCacheStore, "voyages");
    }
}
