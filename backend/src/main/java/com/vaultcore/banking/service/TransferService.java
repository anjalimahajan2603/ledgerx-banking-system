package com.vaultcore.banking.service;

import com.vaultcore.banking.dto.TransferRequest;
import com.vaultcore.banking.dto.TransferResponse;
import com.vaultcore.banking.exception.BadRequestException;
import com.vaultcore.banking.exception.ConflictException;
import com.vaultcore.banking.repository.LedgerTransactionRepository;
import com.vaultcore.banking.security.AuthUser;
import com.vaultcore.banking.service.TransferProcessor.TransferOutcome;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Coordinates idempotent money transfers:
 *   - fast-path replay when the Idempotency-Key was already processed,
 *   - Redis distributed lock per idempotency key to stop concurrent duplicates,
 *   - transactional execution delegated to {@link TransferProcessor},
 *   - account cache invalidation after the commit.
 */
@Service
public class TransferService {

    private static final Duration LOCK_TTL = Duration.ofSeconds(10);
    private static final String LOCK_PREFIX = "vaultcore:lock:transfer:";

    private final TransferProcessor transferProcessor;
    private final RedisLockService redisLockService;
    private final LedgerTransactionRepository ledgerTransactionRepository;
    private final AccountCacheService accountCacheService;

    public TransferService(TransferProcessor transferProcessor,
                           RedisLockService redisLockService,
                           LedgerTransactionRepository ledgerTransactionRepository,
                           AccountCacheService accountCacheService) {
        this.transferProcessor = transferProcessor;
        this.redisLockService = redisLockService;
        this.ledgerTransactionRepository = ledgerTransactionRepository;
        this.accountCacheService = accountCacheService;
    }

    public TransferResponse transfer(AuthUser principal, TransferRequest request, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BadRequestException("Idempotency-Key header is required");
        }
        String key = idempotencyKey.trim();
        if (key.length() > 100) {
            throw new BadRequestException("Idempotency-Key must be at most 100 characters");
        }
        if (request.sourceAccountId().equals(request.destinationAccountId())) {
            throw new BadRequestException("Source and destination accounts must differ");
        }

        var existing = ledgerTransactionRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return transferProcessor.replay(existing.get().getId(), principal);
        }

        String lockKey = LOCK_PREFIX + key;
        String lockToken = redisLockService.tryLock(lockKey, LOCK_TTL);
        if (lockToken == null) {
            throw new ConflictException("A transfer with this Idempotency-Key is already being processed");
        }
        try {
            TransferOutcome outcome = transferProcessor.process(principal, request, key);
            outcome.affectedUserIds().forEach(accountCacheService::evictAccounts);
            return outcome.response();
        } finally {
            redisLockService.unlock(lockKey, lockToken);
        }
    }
}
