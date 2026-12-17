package com.ledgerx.banking.service;

import com.ledgerx.banking.dto.TransferRequest;
import com.ledgerx.banking.dto.TransferResponse;
import com.ledgerx.banking.exception.BadRequestException;
import com.ledgerx.banking.exception.ConflictException;
import com.ledgerx.banking.repository.LedgerTransactionRepository;
import com.ledgerx.banking.security.AuthUser;
import com.ledgerx.banking.service.TransferProcessor.TransferOutcome;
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
    private static final String LOCK_PREFIX = "ledgerx:lock:transfer:";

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
