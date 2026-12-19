package com.vaultcore.banking.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vaultcore.banking.dto.AccountResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Cache-aside helper for account summaries stored in Redis. Any Redis outage
 * degrades gracefully to database reads instead of failing the request.
 */
@Service
public class AccountCacheService {

    private static final Logger log = LoggerFactory.getLogger(AccountCacheService.class);
    private static final String KEY_PREFIX = "vaultcore:accounts:";
    private static final Duration TTL = Duration.ofSeconds(30);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public AccountCacheService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public Optional<List<AccountResponse>> getAccounts(UUID userId) {
        try {
            String json = redisTemplate.opsForValue().get(key(userId));
            if (json == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(json, new TypeReference<List<AccountResponse>>() {
            }));
        } catch (Exception ex) {
            log.warn("Account cache read failed for user {}: {}", userId, ex.getMessage());
            return Optional.empty();
        }
    }

    public void putAccounts(UUID userId, List<AccountResponse> accounts) {
        try {
            redisTemplate.opsForValue().set(key(userId), objectMapper.writeValueAsString(accounts), TTL);
        } catch (Exception ex) {
            log.warn("Account cache write failed for user {}: {}", userId, ex.getMessage());
        }
    }

    public void evictAccounts(UUID userId) {
        try {
            redisTemplate.delete(key(userId));
        } catch (Exception ex) {
            log.warn("Account cache eviction failed for user {}: {}", userId, ex.getMessage());
        }
    }

    private String key(UUID userId) {
        return KEY_PREFIX + userId;
    }
}
