package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.Account;
import com.vaultcore.banking.domain.AccountType;
import com.vaultcore.banking.domain.Role;
import com.vaultcore.banking.domain.User;
import com.vaultcore.banking.dto.AuthResponse;
import com.vaultcore.banking.dto.LoginRequest;
import com.vaultcore.banking.dto.RegisterRequest;
import com.vaultcore.banking.dto.UserResponse;
import com.vaultcore.banking.exception.ConflictException;
import com.vaultcore.banking.exception.NotFoundException;
import com.vaultcore.banking.repository.UserRepository;
import com.vaultcore.banking.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AccountService accountService;
    private final AuditService auditService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtService jwtService,
                       AccountService accountService,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.accountService = accountService;
        this.auditService = auditService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("An account with this email already exists");
        }

        User user = new User();
        user.setEmail(email);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.CUSTOMER);
        User saved = userRepository.save(user);

        Account defaultAccount = accountService.createAccountForUser(saved, "Primary Checking", AccountType.CHECKING, "USD", true);
        auditService.record(email, "USER_REGISTERED", "User", saved.getId().toString(),
                "Customer registered with default account " + defaultAccount.getAccountNumber());

        return new AuthResponse(jwtService.generateToken(saved), UserResponse.from(saved));
    }

    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.password()));

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));
        auditService.record(user.getEmail(), "USER_LOGIN", "User", user.getId().toString(), "User authenticated");
        return new AuthResponse(jwtService.generateToken(user), UserResponse.from(user));
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(UUID userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
        return UserResponse.from(user);
    }
}
