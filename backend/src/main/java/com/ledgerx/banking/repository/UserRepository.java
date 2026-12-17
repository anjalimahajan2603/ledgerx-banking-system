package com.ledgerx.banking.repository;

import com.ledgerx.banking.domain.Role;
import com.ledgerx.banking.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    List<User> findAllByOrderByCreatedAtDesc();
}
