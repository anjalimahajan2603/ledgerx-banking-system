package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.Account;
import com.vaultcore.banking.domain.AccountType;
import com.vaultcore.banking.domain.EntryDirection;
import com.vaultcore.banking.domain.LedgerTransaction;
import com.vaultcore.banking.domain.Role;
import com.vaultcore.banking.domain.TransactionCategory;
import com.vaultcore.banking.domain.TransactionStatus;
import com.vaultcore.banking.domain.TransactionType;
import com.vaultcore.banking.domain.User;
import com.vaultcore.banking.dto.AccountResponse;
import com.vaultcore.banking.dto.CreateAccountRequest;
import com.vaultcore.banking.dto.EntryResponse;
import com.vaultcore.banking.dto.FundAccountRequest;
import com.vaultcore.banking.dto.TransactionResponse;
import com.vaultcore.banking.dto.UpdateTransactionRequest;
import com.vaultcore.banking.exception.BadRequestException;
import com.vaultcore.banking.exception.NotFoundException;
import com.vaultcore.banking.repository.AccountRepository;
import com.vaultcore.banking.repository.LedgerEntryRepository;
import com.vaultcore.banking.repository.LedgerTransactionRepository;
import com.vaultcore.banking.repository.UserRepository;
import com.vaultcore.banking.security.AuthUser;
import com.vaultcore.banking.service.LedgerService.Posting;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class AccountService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final String TREASURY_EMAIL = "treasury@vaultcore.internal";

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final LedgerTransactionRepository ledgerTransactionRepository;
    private final LedgerService ledgerService;
    private final AuditService auditService;
    private final AccountCacheService accountCacheService;
    private final PasswordEncoder passwordEncoder;
    private final BigDecimal welcomeCredit;
    private final SecureRandom random = new SecureRandom();

    public AccountService(AccountRepository accountRepository,
                          UserRepository userRepository,
                          LedgerEntryRepository ledgerEntryRepository,
                          LedgerTransactionRepository ledgerTransactionRepository,
                          LedgerService ledgerService,
                          AuditService auditService,
                          AccountCacheService accountCacheService,
                          PasswordEncoder passwordEncoder,
                          @Value("${app.demo.welcome-credit}") BigDecimal welcomeCredit) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.ledgerTransactionRepository = ledgerTransactionRepository;
        this.ledgerService = ledgerService;
        this.auditService = auditService;
        this.accountCacheService = accountCacheService;
        this.passwordEncoder = passwordEncoder;
        this.welcomeCredit = welcomeCredit;
    }

    /**
     * Creates an account and, when requested, funds it from the treasury account
     * with a double-entry INITIAL_DEPOSIT transaction.
     */
    @Transactional
    public Account createAccountForUser(User user, String name, AccountType accountType, String currency, boolean withWelcomeCredit) {
        if (accountType == AccountType.SYSTEM) {
            throw new BadRequestException("SYSTEM accounts cannot be created through the API");
        }
        String normalizedCurrency = currency.trim().toUpperCase(Locale.ROOT);

        Account account = new Account();
        account.setUser(user);
        account.setName(name.trim());
        account.setAccountNumber(generateAccountNumber());
        account.setAccountType(accountType);
        account.setCurrency(normalizedCurrency);
        account.setActive(true);
        Account saved = accountRepository.saveAndFlush(account);

        auditService.record(user.getEmail(), "ACCOUNT_CREATED", "Account", saved.getId().toString(),
                accountType + " account " + saved.getAccountNumber() + " (" + normalizedCurrency + ")");

        if (withWelcomeCredit && welcomeCredit != null && welcomeCredit.signum() > 0) {
            Account treasury = getOrCreateTreasuryAccount(normalizedCurrency);
            ledgerService.post(user, "welcome-credit:" + saved.getId(), TransactionType.INITIAL_DEPOSIT,
                    TransactionStatus.COMPLETED, "Welcome demo credit", TransactionCategory.INCOME, false, List.of(
                            new Posting(treasury, EntryDirection.DEBIT, welcomeCredit),
                            new Posting(saved, EntryDirection.CREDIT, welcomeCredit)));
        }
        return saved;
    }

    @Transactional
    public AccountResponse createAccount(AuthUser principal, CreateAccountRequest request) {
        User user = userRepository.findById(principal.id())
                .orElseThrow(() -> new NotFoundException("User not found"));
        Account account = createAccountForUser(user, request.name(), request.accountType(), request.currency(), false);
        accountCacheService.evictAccounts(user.getId());
        return toResponse(account, ZERO);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> listAccounts(AuthUser principal) {
        Optional<List<AccountResponse>> cached = accountCacheService.getAccounts(principal.id());
        if (cached.isPresent()) {
            return cached.get();
        }
        List<AccountResponse> accounts = accountRepository.findByUserIdOrderByCreatedAtAsc(principal.id())
                .stream()
                .map(account -> toResponse(account, balanceOf(account.getId()), principal.email()))
                .toList();
        accountCacheService.putAccounts(principal.id(), accounts);
        return accounts;
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccount(UUID accountId, AuthUser principal) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new NotFoundException("Account not found"));
        requireOwnerOrAdmin(account, principal);
        return toResponse(account, balanceOf(accountId), account.getUser().getEmail());
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> listAccountTransactions(UUID accountId, AuthUser principal, int limit) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new NotFoundException("Account not found"));
        requireOwnerOrAdmin(account, principal);
        return ledgerTransactionRepository.findForAccount(accountId, PageRequest.of(0, clampLimit(limit)))
                .stream()
                .map(transaction -> toTransactionResponse(transaction, principal))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> listUserTransactions(AuthUser principal, int limit) {
        return ledgerTransactionRepository.findForUser(principal.id(), PageRequest.of(0, clampLimit(limit)))
                .stream()
                .map(transaction -> toTransactionResponse(transaction, principal))
                .toList();
    }

    @Transactional
    public TransactionResponse updateTransactionMetadata(UUID transactionId,
                                                         UpdateTransactionRequest request,
                                                         AuthUser principal) {
        LedgerTransaction transaction = ledgerTransactionRepository.findById(transactionId)
                .orElseThrow(() -> new NotFoundException("Transaction not found"));
        if (transaction.getInitiatedBy() == null || !transaction.getInitiatedBy().getId().equals(principal.id())) {
            throw new NotFoundException("Transaction not found");
        }
        transaction.setCategory(request.category());
        transaction.setRecurring(Boolean.TRUE.equals(request.recurring()));
        LedgerTransaction saved = ledgerTransactionRepository.save(transaction);
        auditService.record(principal.email(), "TRANSACTION_METADATA_UPDATED", "LedgerTransaction",
                saved.getId().toString(),
                "category=" + saved.getCategory() + " recurring=" + saved.isRecurring());
        return toTransactionResponse(saved, principal);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> listAllAccounts() {
        return accountRepository.findAll().stream()
                .map(account -> toResponse(account, balanceOf(account.getId())))
                .toList();
    }

    @Transactional
    public AccountResponse fundAccount(UUID accountId, FundAccountRequest request, AuthUser admin) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new NotFoundException("Account not found"));
        if (account.getAccountType() == AccountType.SYSTEM) {
            throw new BadRequestException("System treasury accounts cannot be funded");
        }
        Account treasury = getOrCreateTreasuryAccount(account.getCurrency());

        UUID first = account.getId().compareTo(treasury.getId()) < 0 ? account.getId() : treasury.getId();
        UUID second = first.equals(account.getId()) ? treasury.getId() : account.getId();
        accountRepository.findByIdForUpdate(first);
        accountRepository.findByIdForUpdate(second);

        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        String description = request.description() == null || request.description().isBlank()
                ? "Admin funding" : request.description().trim();
        ledgerService.post(account.getUser(), "admin-funding:" + UUID.randomUUID(), TransactionType.ADMIN_FUNDING,
                TransactionStatus.COMPLETED, description, TransactionCategory.INCOME, false, List.of(
                        new Posting(treasury, EntryDirection.DEBIT, amount),
                        new Posting(account, EntryDirection.CREDIT, amount)));

        accountCacheService.evictAccounts(account.getUser().getId());
        return toResponse(account, balanceOf(accountId));
    }

    private Account getOrCreateTreasuryAccount(String currency) {
        return accountRepository.findFirstByAccountTypeAndCurrency(AccountType.SYSTEM, currency)
                .orElseGet(() -> {
                    User treasuryUser = userRepository.findByEmailIgnoreCase(TREASURY_EMAIL)
                            .orElseGet(() -> {
                                User system = new User();
                                system.setEmail(TREASURY_EMAIL);
                                system.setFullName("VaultCore Treasury");
                                system.setRole(Role.ADMIN);
                                system.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
                                return userRepository.save(system);
                            });
                    Account treasury = new Account();
                    treasury.setUser(treasuryUser);
                    treasury.setName("Treasury Funding Account " + currency);
                    treasury.setAccountNumber(generateAccountNumber());
                    treasury.setAccountType(AccountType.SYSTEM);
                    treasury.setCurrency(currency);
                    treasury.setActive(true);
                    return accountRepository.save(treasury);
                });
    }

    private void requireOwnerOrAdmin(Account account, AuthUser principal) {
        boolean owner = account.getUser().getId().equals(principal.id());
        if (!owner && principal.role() != Role.ADMIN) {
            throw new NotFoundException("Account not found");
        }
    }

    private BigDecimal balanceOf(UUID accountId) {
        BigDecimal sum = ledgerEntryRepository.sumBalance(accountId, EntryDirection.CREDIT);
        return sum == null ? ZERO : sum.setScale(2, RoundingMode.HALF_UP);
    }

    private String generateAccountNumber() {
        for (int attempt = 0; attempt < 10; attempt++) {
            String candidate = "LX" + String.format("%010d", random.nextLong(10_000_000_000L));
            if (!accountRepository.existsByAccountNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate a unique account number");
    }

    private static int clampLimit(int limit) {
        return Math.min(Math.max(limit, 1), 200);
    }

    private static AccountResponse toResponse(Account account, BigDecimal balance) {
        return toResponse(account, balance, account.getUser().getEmail());
    }

    private static AccountResponse toResponse(Account account, BigDecimal balance, String ownerEmail) {
        return new AccountResponse(
                account.getId(),
                account.getUser().getId(),
                ownerEmail,
                account.getAccountNumber(),
                account.getName(),
                account.getAccountType(),
                account.getCurrency(),
                balance,
                account.isActive(),
                account.getCreatedAt());
    }

    private static TransactionResponse toTransactionResponse(LedgerTransaction transaction, AuthUser principal) {
        List<EntryResponse> entries = transaction.getEntries().stream()
                .map(entry -> new EntryResponse(
                        entry.getAccount().getId(),
                        entry.getAccount().getAccountNumber(),
                        entry.getAccount().getName(),
                        entry.getDirection(),
                        entry.getAmount(),
                        entry.getCurrency()))
                .toList();
        boolean editable = transaction.getInitiatedBy() != null
                && transaction.getInitiatedBy().getId().equals(principal.id());
        return new TransactionResponse(
                transaction.getId(),
                transaction.getReference(),
                transaction.getType(),
                transaction.getStatus(),
                transaction.getCategory(),
                transaction.isRecurring(),
                transaction.getDescription(),
                transaction.getCreatedAt(),
                editable,
                entries);
    }
}
