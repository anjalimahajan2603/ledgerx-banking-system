package com.vaultcore.banking.repository;

import com.vaultcore.banking.domain.EntryDirection;
import com.vaultcore.banking.domain.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    @Query("""
            select sum(case when e.direction = :credit then e.amount else -e.amount end)
            from LedgerEntry e
            where e.account.id = :accountId
            """)
    BigDecimal sumBalance(@Param("accountId") UUID accountId, @Param("credit") EntryDirection credit);

    @Query("""
            select count(distinct e.transaction.id)
            from LedgerEntry e
            where e.account.id = :accountId
              and e.direction = :debit
              and e.transaction.createdAt >= :since
            """)
    long countOutgoingSince(@Param("accountId") UUID accountId,
                            @Param("debit") EntryDirection debit,
                            @Param("since") Instant since);
}
