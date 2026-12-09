package com.harborflow.cache;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Set;
import java.util.Optional;

@Component
public class RedisCacheStore {
    private final ObjectProvider<StringRedisTemplate> redisTemplate;

    public RedisCacheStore(ObjectProvider<StringRedisTemplate> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public boolean available() {
        try {
            return redisTemplate.getIfAvailable() != null;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public void put(String cacheName, String key, String value, Duration ttl) {
        StringRedisTemplate template = requiredTemplate();
        template.opsForValue().set(namespaced(cacheName, key), value, ttl);
    }

    public Optional<String> get(String cacheName, String key) {
        StringRedisTemplate template = redisTemplate.getIfAvailable();
        if (template == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(template.opsForValue().get(namespaced(cacheName, key)));
    }

    public void evict(String cacheName, String key) {
        StringRedisTemplate template = redisTemplate.getIfAvailable();
        if (template != null) {
            template.delete(namespaced(cacheName, key));
        }
    }

    public void clear(String cacheName) {
        StringRedisTemplate template = redisTemplate.getIfAvailable();
        if (template != null) {
            Set<String> keys = template.keys("harborflow:" + cacheName + ":*");
            if (keys != null && !keys.isEmpty()) {
                template.delete(keys);
            }
        }
    }

    private StringRedisTemplate requiredTemplate() {
        StringRedisTemplate template = redisTemplate.getIfAvailable();
        if (template == null) {
            throw new IllegalStateException("RedisTemplate is not available");
        }
        return template;
    }

    private String namespaced(String cacheName, String key) {
        return "harborflow:" + cacheName + ":" + key;
    }
}
