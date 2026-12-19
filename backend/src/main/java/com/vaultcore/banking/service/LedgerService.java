package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.Account;
import com.vaultcore.banking.domain.EntryDirection;
import com.vaultcore.banking.domain.LedgerEntry;
import com.vaultcore.banking.domain.LedgerTransaction;
import com.vaultcore.banking.domain.TransactionCategory;
import com.vaultcore.banking.domain.TransactionStatus;
import com.vaultcore.banking.domain.TransactionType;
import com.vaultcore.banking.domain.User;
import com.vaultcore.banking.repository.LedgerTransactionRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The single writer for the double-entry ledger. Every transaction must contain
 * at least two postings and total debits must equal total credits per currency.
 * Callers are responsible for locking accounts and owning the DB transaction.
 */
@Service
public class LedgerService {

    private final LedgerTransactionRepository transactionRepository;
    private final AuditService auditService;

    public LedgerService(LedgerTransactionRepository transactionRepository, AuditService auditService) {
        this.transactionRepository = transactionRepository;
        this.auditService = auditService;
    }

    public LedgerTransaction post(User initiatedBy,
                                  String idempotencyKey,
                                  TransactionType type,
                                  TransactionStatus status,
                                  String description,
                                  List<Posting> postings) {
        return post(initiatedBy, idempotencyKey, type, status, description,
                TransactionCategory.UNCATEGORIZED, false, postings);
    }

    public LedgerTransaction post(User initiatedBy,
                                  String idempotencyKey,
                                  TransactionType type,
                                  TransactionStatus status,
                                  String description,
                                  TransactionCategory category,
                                  boolean recurring,
                                  List<Posting> postings) {
        if (postings == null || postings.size() < 2) {
            throw new IllegalStateException("A double-entry transaction requires at least two postings");
        }
        verifyBalanced(postings);

        LedgerTransaction transaction = new LedgerTransaction();
        transaction.setIdempotencyKey(idempotencyKey);
        transaction.setReference(generateReference());
        transaction.setType(type);
        transaction.setStatus(status);
        transaction.setCategory(category);
        transaction.setRecurring(recurring);
        transaction.setDescription(description);
        transaction.setInitiatedBy(initiatedBy);
        for (Posting posting : postings) {
            transaction.addEntry(new LedgerEntry(
                    posting.account(),
                    posting.direction(),
                    posting.amount(),
                    posting.account().getCurrency()));
        }

        LedgerTransaction saved = transactionRepository.saveAndFlush(transaction);
        auditService.record(
                initiatedBy != null ? initiatedBy.getEmail() : "system",
                type.name() + "_POSTED",
                "LedgerTransaction",
                saved.getId().toString(),
                saved.getReference() + " status=" + status + " postings=" + postings.size());
        return saved;
    }

    private void verifyBalanced(List<Posting> postings) {
        Map<String, BigDecimal> debits = new HashMap<>();
        Map<String, BigDecimal> credits = new HashMap<>();
        for (Posting posting : postings) {
            if (posting.amount() == null || posting.amount().signum() <= 0) {
                throw new IllegalArgumentException("Every posting amount must be positive");
            }
            String currency = posting.account().getCurrency();
            Map<String, BigDecimal> bucket = posting.direction() == EntryDirection.DEBIT ? debits : credits;
            bucket.merge(currency, posting.amount(), BigDecimal::add);
        }
        Set<String> currencies = new HashSet<>(debits.keySet());
        currencies.addAll(credits.keySet());
        for (String currency : currencies) {
            BigDecimal debitTotal = debits.getOrDefault(currency, BigDecimal.ZERO);
            BigDecimal creditTotal = credits.getOrDefault(currency, BigDecimal.ZERO);
            if (debitTotal.compareTo(creditTotal) != 0) {
                throw new IllegalStateException("Unbalanced ledger transaction for " + currency
                        + ": debits=" + debitTotal + " credits=" + creditTotal);
            }
        }
    }

    private String generateReference() {
        return "TX-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(Locale.ROOT);
    }

    public record Posting(Account account, EntryDirection direction, BigDecimal amount) {
    }
}
