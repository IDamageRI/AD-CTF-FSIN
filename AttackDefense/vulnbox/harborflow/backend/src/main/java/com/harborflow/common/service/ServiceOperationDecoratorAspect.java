package com.harborflow.common.service;

import com.harborflow.cache.CacheRegistry;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Aspect
@Component
public class ServiceOperationDecoratorAspect {
    private static final Logger log = LoggerFactory.getLogger(ServiceOperationDecoratorAspect.class);
    private final CacheRegistry cacheRegistry;

    public ServiceOperationDecoratorAspect(CacheRegistry cacheRegistry) {
        this.cacheRegistry = cacheRegistry;
    }

    @Around("within(com.harborflow..service..*) && @annotation(transactional)")
    public Object decorate(ProceedingJoinPoint joinPoint, Transactional transactional) throws Throwable {
        long started = System.nanoTime();
        String operation = joinPoint.getSignature().toShortString();
        try {
            Object result = joinPoint.proceed();
            if (!transactional.readOnly()) {
                cacheRegistry.markInvalidated(cacheName(operation));
            }
            log.debug("service.operation ok operation={} durationMs={}", operation, elapsedMs(started));
            return result;
        } catch (Throwable ex) {
            log.warn("service.operation failed operation={} durationMs={} error={}", operation, elapsedMs(started), ex.getMessage());
            throw ex;
        }
    }

    private long elapsedMs(long started) {
        return (System.nanoTime() - started) / 1_000_000L;
    }

    private String cacheName(String operation) {
        String value = operation.toLowerCase(Locale.ROOT);
        if (value.contains("vessel")) {
            return "vessels";
        }
        if (value.contains("voyage")) {
            return "voyages";
        }
        if (value.contains("document")) {
            return "documents";
        }
        if (value.contains("report")) {
            return "report-exports";
        }
        if (value.contains("integration")) {
            return "integration-payloads";
        }
        if (value.contains("accesslink")) {
            return "access-links";
        }
        return "domain";
    }
}
