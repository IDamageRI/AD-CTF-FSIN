package com.harborflow.cache;

import org.springframework.stereotype.Component;

@Component
public class AccessLinkCache extends AbstractInMemoryCache {
    public AccessLinkCache(CacheRegistry cacheRegistry, RedisCacheStore redisCacheStore) {
        super(cacheRegistry, redisCacheStore, "access-links");
    }
}
