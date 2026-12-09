package com.harborflow.cache;

import org.springframework.stereotype.Component;

@Component
public class TokenCache extends AbstractInMemoryCache {
    public TokenCache(CacheRegistry cacheRegistry, RedisCacheStore redisCacheStore) {
        super(cacheRegistry, redisCacheStore, "tokens");
    }
}
