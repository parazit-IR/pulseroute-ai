package com.pulseroute.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PolicyCacheService {

    private static final Logger log = LoggerFactory.getLogger(PolicyCacheService.class);
    public static final String CACHE_KEY = "pulseroute:policy:active";

    public record CachedPolicyPayload(long epoch, List<ActivePolicySnapshot> policies) {}

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Map<String, String> fallbackCache = new ConcurrentHashMap<>();

    public PolicyCacheService(
            @Autowired(required = false) StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public Optional<List<ActivePolicySnapshot>> getIfEpochMatches(long currentEpoch) {
        try {
            String raw = readRaw();
            if (raw == null || raw.isBlank()) {
                return Optional.empty();
            }
            CachedPolicyPayload payload = objectMapper.readValue(raw, CachedPolicyPayload.class);
            if (payload != null && payload.epoch() == currentEpoch && payload.policies() != null) {
                return Optional.of(payload.policies());
            }
            return Optional.empty();
        } catch (Exception ex) {
            log.debug("Policy cache read failed; falling back to authoritative DB read: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public void put(long epoch, List<ActivePolicySnapshot> policies) {
        try {
            String json = objectMapper.writeValueAsString(new CachedPolicyPayload(epoch, policies));
            fallbackCache.put(CACHE_KEY, json);
            if (redisTemplate != null) {
                try {
                    redisTemplate.opsForValue().set(CACHE_KEY, json);
                } catch (Exception ex) {
                    log.debug("Redis unavailable for policy cache write; using in-memory cache: {}", ex.getMessage());
                }
            }
        } catch (Exception ex) {
            log.debug("Failed to serialize policy cache payload: {}", ex.getMessage());
        }
    }

    public void evict() {
        fallbackCache.remove(CACHE_KEY);
        if (redisTemplate != null) {
            try {
                redisTemplate.delete(CACHE_KEY);
            } catch (Exception ex) {
                log.debug("Redis unavailable for policy cache eviction: {}", ex.getMessage());
            }
        }
    }

    public void putStaleEntryForTesting(long staleEpoch, List<ActivePolicySnapshot> policies) {
        put(staleEpoch, policies);
    }

    private String readRaw() {
        if (redisTemplate != null) {
            try {
                String fromRedis = redisTemplate.opsForValue().get(CACHE_KEY);
                if (fromRedis != null) {
                    return fromRedis;
                }
            } catch (Exception ex) {
                log.debug("Redis unavailable for policy cache read; using in-memory cache: {}", ex.getMessage());
            }
        }
        return fallbackCache.get(CACHE_KEY);
    }
}
