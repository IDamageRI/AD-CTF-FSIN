package com.harborflow.cache;

import org.springframework.stereotype.Component;

@Component
public class ReportExportCache extends AbstractInMemoryCache {
    public ReportExportCache(CacheRegistry cacheRegistry, RedisCacheStore redisCacheStore) {
        super(cacheRegistry, redisCacheStore, "report-exports");
    }
}
