package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.Account;
import com.vaultcore.banking.domain.EntryDirection;
import com.vaultcore.banking.domain.FraudAlert;
import com.vaultcore.banking.domain.FraudSeverity;
import com.vaultcore.banking.domain.LedgerEntry;
import com.vaultcore.banking.domain.LedgerTransaction;
import com.vaultcore.banking.domain.TransactionStatus;
import com.vaultcore.banking.domain.TransactionType;
import com.vaultcore.banking.dto.FraudAlertResponse;
import com.vaultcore.banking.dto.TransferRequest;
import com.vaultcore.banking.dto.TransferResponse;
import com.vaultcore.banking.exception.BadRequestException;
import com.vaultcore.banking.exception.ConflictException;
import com.vaultcore.banking.exception.InsufficientFundsException;
import com.vaultcore.banking.exception.NotFoundException;
import com.vaultcore.banking.repository.AccountRepository;
import com.vaultcore.banking.repository.FraudAlertRepository;
import com.vaultcore.banking.repository.LedgerEntryRepository;
import com.vaultcore.banking.repository.LedgerTransactionRepository;
import com.vaultcore.banking.security.AuthUser;
import com.vaultcore.banking.service.LedgerService.Posting;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Executes a transfer inside a single database transaction:
 *   1. pessimistic row locks on both accounts (in deterministic order),
 *   2. balance check derived from the double-entry ledger,
 *   3. fraud screening,
 *   4. balanced ledger postings (DEBIT source, CREDIT destination),
 *   5. fraud alert persistence.
 * Any failure rolls the whole unit of work back.
 */
@Service
public class TransferProcessor {

    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final LedgerTransactionRepository ledgerTransactionRepository;
    private final FraudAlertRepository fraudAlertRepository;
    private final FraudDetectionService fraudDetectionService;
    private final LedgerService ledgerService;
    private final AuditService auditService;
    private final int velocityWindowMinutes;

    public TransferProcessor(AccountRepository accountRepository,
                             LedgerEntryRepository ledgerEntryRepository,
                             LedgerTransactionRepository ledgerTransactionRepository,
                             FraudAlertRepository fraudAlertRepository,
                             FraudDetectionService fraudDetectionService,
                             LedgerService ledgerService,
                             AuditService auditService,
                             @Value("${app.fraud.velocity-window-minutes}") int velocityWindowMinutes) {
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.ledgerTransactionRepository = ledgerTransactionRepository;
        this.fraudAlertRepository = fraudAlertRepository;
        this.fraudDetectionService = fraudDetectionService;
        this.ledgerService = ledgerService;
        this.auditService = auditService;
        this.velocityWindowMinutes = velocityWindowMinutes;
    }

    @Transactional
    public TransferOutcome process(AuthUser principal, TransferRequest request, String idempotencyKey) {
        var existing = ledgerTransactionRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return replayOutcome(existing.get(), principal);
        }

        UUID sourceId = request.sourceAccountId();
        UUID destinationId = request.destinationAccountId();
        if (sourceId.equals(destinationId)) {
            throw new BadRequestException("Source and destination accounts must differ");
        }
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);

        Account source = accountRepository.findById(sourceId)
                .orElseThrow(() -> new NotFoundException("Source account not found"));
        Account destination = accountRepository.findById(destinationId)
                .orElseThrow(() -> new NotFoundException("Destination account not found"));
        if (!source.getUser().getId().equals(principal.id())) {
            throw new NotFoundException("Source account not found");
        }
        if (!source.isActive() || !destination.isActive()) {
            throw new BadRequestException("Both accounts must be active");
        }
        if (!source.getCurrency().equals(destination.getCurrency())) {
            throw new BadRequestException("Cross-currency transfers are not supported");
        }

        UUID first = sourceId.compareTo(destinationId) < 0 ? sourceId : destinationId;
        UUID second = first.equals(sourceId) ? destinationId : sourceId;
        Account lockedFirst = accountRepository.findByIdForUpdate(first)
                .orElseThrow(() -> new NotFoundException("Account not found"));
        Account lockedSecond = accountRepository.findByIdForUpdate(second)
                .orElseThrow(() -> new NotFoundException("Account not found"));
        Account lockedSource = first.equals(sourceId) ? lockedFirst : lockedSecond;
        Account lockedDestination = first.equals(sourceId) ? lockedSecond : lockedFirst;

        BigDecimal sourceBalance = currentBalance(sourceId);
        if (sourceBalance.compareTo(amount) < 0) {
            throw new InsufficientFundsException("Insufficient funds: available " + sourceBalance + " " + source.getCurrency());
        }

        Instant velocityCutoff = Instant.now().minus(velocityWindowMinutes, ChronoUnit.MINUTES);
        long recentOutgoing = ledgerEntryRepository.countOutgoingSince(sourceId, EntryDirection.DEBIT, velocityCutoff);
        List<FraudAlert> alerts = fraudDetectionService.evaluate(lockedSource, amount, recentOutgoing);
        boolean highRisk = alerts.stream().anyMatch(alert -> alert.getSeverity() == FraudSeverity.HIGH);
        TransactionStatus status = highRisk ? TransactionStatus.FLAGGED : TransactionStatus.COMPLETED;

        String description = request.description() == null || request.description().isBlank()
                ? "Transfer" : request.description().trim();

        LedgerTransaction transaction = ledgerService.post(lockedSource.getUser(), idempotencyKey,
                TransactionType.TRANSFER, status, description, request.category(), request.recurring(), List.of(
                        new Posting(lockedSource, EntryDirection.DEBIT, amount),
                        new Posting(lockedDestination, EntryDirection.CREDIT, amount)));

        List<FraudAlertResponse> alertResponses = List.of();
        if (!alerts.isEmpty()) {
            for (FraudAlert alert : alerts) {
                alert.setTransaction(transaction);
            }
            List<FraudAlert> savedAlerts = fraudAlertRepository.saveAll(alerts);
            alertResponses = savedAlerts.stream().map(FraudAlertResponse::from).toList();
            auditService.record(principal.email(), "FRAUD_ALERTS_RAISED", "LedgerTransaction",
                    transaction.getId().toString(), alerts.size() + " fraud rule(s) triggered");
        }

        BigDecimal sourceBalanceAfter = sourceBalance.subtract(amount);
        TransferResponse response = new TransferResponse(
                transaction.getId(),
                transaction.getReference(),
                status,
                amount,
                lockedSource.getCurrency(),
                sourceId,
                sourceBalanceAfter,
                destinationId,
                idempotencyKey,
                transaction.getCategory(),
                transaction.isRecurring(),
                false,
                alertResponses);

        Set<UUID> affectedUsers = Set.of(lockedSource.getUser().getId(), lockedDestination.getUser().getId());
        return new TransferOutcome(response, affectedUsers);
    }

    @Transactional(readOnly = true)
    public TransferResponse replay(UUID transactionId, AuthUser principal) {
        LedgerTransaction transaction = ledgerTransactionRepository.findById(transactionId)
                .orElseThrow(() -> new NotFoundException("Transaction not found"));
        return replayOutcome(transaction, principal).response();
    }

    private TransferOutcome replayOutcome(LedgerTransaction transaction, AuthUser principal) {
        if (transaction.getType() != TransactionType.TRANSFER
                || transaction.getInitiatedBy() == null
                || !transaction.getInitiatedBy().getId().equals(principal.id())) {
            throw new ConflictException("Idempotency-Key has already been used for a different request");
        }
        List<LedgerEntry> entries = transaction.getEntries();
        LedgerEntry debit = entries.stream().filter(e -> e.getDirection() == EntryDirection.DEBIT).findFirst()
                .orElseThrow(() -> new IllegalStateException("Transfer transaction is missing a debit entry"));
        LedgerEntry credit = entries.stream().filter(e -> e.getDirection() == EntryDirection.CREDIT).findFirst()
                .orElseThrow(() -> new IllegalStateException("Transfer transaction is missing a credit entry"));

        UUID sourceId = debit.getAccount().getId();
        UUID destinationId = credit.getAccount().getId();
        BigDecimal sourceBalanceAfter = currentBalance(sourceId);

        List<FraudAlertResponse> alerts = fraudAlertRepository
                .findByTransactionIdOrderByCreatedAtAsc(transaction.getId())
                .stream()
                .map(FraudAlertResponse::from)
                .toList();

        TransferResponse response = new TransferResponse(
                transaction.getId(),
                transaction.getReference(),
                transaction.getStatus(),
                debit.getAmount(),
                debit.getCurrency(),
                sourceId,
                sourceBalanceAfter,
                destinationId,
                transaction.getIdempotencyKey(),
                transaction.getCategory(),
                transaction.isRecurring(),
                true,
                alerts);

        Set<UUID> affectedUsers = Set.of(debit.getAccount().getUser().getId(), credit.getAccount().getUser().getId());
        return new TransferOutcome(response, affectedUsers);
    }

    private BigDecimal currentBalance(UUID accountId) {
        BigDecimal sum = ledgerEntryRepository.sumBalance(accountId, EntryDirection.CREDIT);
        return sum == null ? BigDecimal.ZERO.setScale(2) : sum.setScale(2, RoundingMode.HALF_UP);
    }

    public record TransferOutcome(TransferResponse response, Set<UUID> affectedUserIds) {
    }
}
