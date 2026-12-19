package com.vaultcore.banking.config;

import com.vaultcore.banking.domain.AccountType;
import com.vaultcore.banking.domain.Role;
import com.vaultcore.banking.domain.User;
import com.vaultcore.banking.repository.UserRepository;
import com.vaultcore.banking.service.AccountService;
import com.vaultcore.banking.service.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Optionally bootstraps an ADMIN user from ADMIN_EMAIL / ADMIN_PASSWORD.
 * The admin also receives a funded default checking account so the dashboard
 * is usable immediately. Nothing happens when the env vars are left blank.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccountService accountService;
    private final AuditService auditService;
    private final String adminEmail;
    private final String adminPassword;

    public AdminBootstrap(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          AccountService accountService,
                          AuditService auditService,
                          @Value("${app.bootstrap.admin-email:}") String adminEmail,
                          @Value("${app.bootstrap.admin-password:}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.accountService = accountService;
        this.auditService = auditService;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            return;
        }
        String email = adminEmail.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }

        User admin = new User();
        admin.setEmail(email);
        admin.setFullName("VaultCore Administrator");
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setRole(Role.ADMIN);
        User saved = userRepository.save(admin);

        accountService.createAccountForUser(saved, "Admin Checking", AccountType.CHECKING, "USD", true);
        auditService.record(email, "ADMIN_BOOTSTRAPPED", "User", saved.getId().toString(), "Admin user created from environment configuration");
        log.info("Bootstrapped admin user {}", email);
    }
}
