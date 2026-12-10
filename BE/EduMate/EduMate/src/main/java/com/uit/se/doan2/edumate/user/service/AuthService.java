package com.uit.se.doan2.edumate.user.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.security.CurrentUser;
import com.uit.se.doan2.edumate.security.JwtTokenService;
import com.uit.se.doan2.edumate.user.domain.dto.request.LoginRequest;
import com.uit.se.doan2.edumate.user.domain.dto.response.LoginResponse;
import com.uit.se.doan2.edumate.user.domain.entity.User;
import com.uit.se.doan2.edumate.user.repository.UserRepository;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final String dummyHash;

    public AuthService(UserRepository userRepository, UserService userService,
            PasswordEncoder passwordEncoder, JwtTokenService jwtTokenService) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String username = normalizeLoginUsername(request.username());
        if (request.password() == null || request.password().isBlank()
                || !PasswordPolicy.isBcryptLength(request.password())) {
            throw invalidCredentials();
        }
        Optional<User> found = userRepository.findByUsername(username);
        String hash = found.map(User::getPasswordHash).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(request.password(), hash);
        User user = found.orElse(null);
        if (!matches || user == null || !user.isEnabled()) {
            throw invalidCredentials();
        }
        String token = jwtTokenService.issue(user.getId(), user.getTokenVersion());
        return new LoginResponse(token, "Bearer", jwtTokenService.expiresIn(), userService.toResponse(user));
    }

    @Transactional
    public void logout(CurrentUser principal) {
        User user = userRepository.findByIdForUpdate(principal.id()).orElseThrow(AuthService::unauthenticated);
        if (!user.isEnabled() || user.getTokenVersion() != principal.tokenVersion()) {
            throw unauthenticated();
        }
        user.revokeTokens();
        userRepository.flush();
    }

    private static String normalizeLoginUsername(String value) {
        try {
            return UsernameNormalizer.normalize(value);
        } catch (AppException exception) {
            throw invalidCredentials();
        }
    }

    private static AppException invalidCredentials() {
        return new AppException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid credentials");
    }

    private static AppException unauthenticated() {
        return new AppException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication required");
    }
}
