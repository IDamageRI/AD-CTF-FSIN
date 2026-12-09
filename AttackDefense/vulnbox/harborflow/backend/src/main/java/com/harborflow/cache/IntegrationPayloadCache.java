package com.harborflow.cache;

import org.springframework.stereotype.Component;

@Component
public class IntegrationPayloadCache extends AbstractInMemoryCache {
    public IntegrationPayloadCache(CacheRegistry cacheRegistry, RedisCacheStore redisCacheStore) {
        super(cacheRegistry, redisCacheStore, "integration-payloads");
    }
}
