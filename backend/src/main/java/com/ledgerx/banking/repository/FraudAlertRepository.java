package com.ledgerx.banking.repository;

import com.ledgerx.banking.domain.FraudAlert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FraudAlertRepository extends JpaRepository<FraudAlert, UUID> {

    List<FraudAlert> findAllByOrderByCreatedAtDesc();

    List<FraudAlert> findByTransactionIdOrderByCreatedAtAsc(UUID transactionId);
}
