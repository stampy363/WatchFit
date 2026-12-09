
package com.example.watchfit.api.service;

import com.example.watchfit.api.dto.*;
import com.example.watchfit.api.entity.UserEntity;
import com.example.watchfit.api.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
        UserRepository repository,
        PasswordEncoder passwordEncoder,
        JwtService jwtService
    ) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        String displayName = request.displayName().trim();
        validatePasswordBytes(request.password());

        if (repository.existsByEmail(email)) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "A user with this email already exists"
            );
        }

        UserEntity user = new UserEntity();
        user.setProfileId(UUID.randomUUID().toString());
        user.setDisplayName(displayName);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));

        repository.saveAndFlush(user);

        return createResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());

        UserEntity user = repository.findByEmail(email)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid email or password"
            ));

        if (!passwordEncoder.matches(
            request.password(),
            user.getPasswordHash()
        )) {
            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid email or password"
            );
        }

        return createResponse(user);
    }

    @Transactional
    public void changePassword(
        String profileId,
        ChangePasswordRequest request
    ) {
        validatePasswordBytes(request.newPassword());

        UserEntity user = repository.findByProfileId(profileId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "User not found"
            ));

        if (!passwordEncoder.matches(
            request.currentPassword(),
            user.getPasswordHash()
        )) {
            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Current password is incorrect"
            );
        }

        if (passwordEncoder.matches(
            request.newPassword(),
            user.getPasswordHash()
        )) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "New password must differ from the current password"
            );
        }

        user.setPasswordHash(
            passwordEncoder.encode(request.newPassword())
        );

        repository.save(user);
    }

    private AuthResponse createResponse(UserEntity user) {
        String token = jwtService.generateToken(
            user.getEmail(),
            user.getProfileId()
        );

        return new AuthResponse(
            token,
            "Bearer",
            jwtService.getExpirationSeconds(),
            user.getId(),
            user.getProfileId(),
            user.getDisplayName(),
            user.getEmail()
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private void validatePasswordBytes(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Password exceeds the BCrypt limit of 72 UTF-8 bytes"
            );
        }
    }
}
