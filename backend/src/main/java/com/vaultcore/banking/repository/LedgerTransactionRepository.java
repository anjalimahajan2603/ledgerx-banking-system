package com.vaultcore.banking.repository;

import com.vaultcore.banking.domain.LedgerTransaction;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LedgerTransactionRepository extends JpaRepository<LedgerTransaction, UUID> {

    Optional<LedgerTransaction> findByIdempotencyKey(String idempotencyKey);

    @EntityGraph(attributePaths = {"entries", "entries.account", "initiatedBy"})
    @Query("""
            select t from LedgerTransaction t
            where t.id in (
                select e.transaction.id from LedgerEntry e where e.account.user.id = :userId
            )
            order by t.createdAt desc
            """)
    List<LedgerTransaction> findForUser(@Param("userId") UUID userId, Pageable pageable);

    @EntityGraph(attributePaths = {"entries", "entries.account", "initiatedBy"})
    @Query("""
            select t from LedgerTransaction t
            where t.id in (
                select e.transaction.id from LedgerEntry e where e.account.id = :accountId
            )
            order by t.createdAt desc
            """)
    List<LedgerTransaction> findForAccount(@Param("accountId") UUID accountId, Pageable pageable);

    @EntityGraph(attributePaths = {"entries", "entries.account", "entries.account.user"})
    @Query("""
            select distinct t from LedgerTransaction t
            join t.entries e
            where e.account.user.id = :userId
              and t.createdAt >= :from
              and t.createdAt < :to
            order by t.createdAt desc
            """)
    List<LedgerTransaction> findForUserBetween(@Param("userId") UUID userId,
                                               @Param("from") Instant from,
                                               @Param("to") Instant to);
}
