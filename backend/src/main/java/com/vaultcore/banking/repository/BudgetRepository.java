package com.vaultcore.banking.repository;

import com.vaultcore.banking.domain.Budget;
import com.vaultcore.banking.domain.TransactionCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BudgetRepository extends JpaRepository<Budget, UUID> {

    List<Budget> findByUserIdOrderByCategoryAscCurrencyAsc(UUID userId);

    List<Budget> findByUserIdAndCurrencyOrderByCategoryAsc(UUID userId, String currency);

    Optional<Budget> findByIdAndUserId(UUID id, UUID userId);

    Optional<Budget> findByUserIdAndCategoryAndCurrency(UUID userId, TransactionCategory category, String currency);

    boolean existsByUserIdAndCategoryAndCurrency(UUID userId, TransactionCategory category, String currency);
}
