package com.uit.se.doan2.edumate.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.security.CurrentUser;
import com.uit.se.doan2.edumate.security.JwtTokenService;
import com.uit.se.doan2.edumate.security.RefreshTokenProperties;
import com.uit.se.doan2.edumate.user.domain.dto.request.LoginRequest;
import com.uit.se.doan2.edumate.user.domain.dto.response.LoginResponse;
import com.uit.se.doan2.edumate.user.domain.entity.RefreshToken;
import com.uit.se.doan2.edumate.user.domain.entity.User;
import com.uit.se.doan2.edumate.user.repository.RefreshTokenRepository;
import com.uit.se.doan2.edumate.user.repository.UserRepository;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenRepository refreshTokens;
    private final RefreshTokenProperties refreshProperties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    public AuthService(UserRepository userRepository, UserService userService,
            PasswordEncoder passwordEncoder, JwtTokenService jwtTokenService, RefreshTokenRepository refreshTokens,
            RefreshTokenProperties refreshProperties, Clock clock) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokens = refreshTokens;
        this.refreshProperties = refreshProperties;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public IssuedSession login(LoginRequest request) {
        String username = normalizeLoginUsername(request.username());
        if (request.password() == null || request.password().isBlank()
                || !PasswordPolicy.isBcryptLength(request.password())) {
            throw invalidCredentials();
        }
        Optional<User> found = userRepository.findByUsernameForUpdate(username);
        String hash = found.map(User::getPasswordHash).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(request.password(), hash);
        User user = found.orElse(null);
        if (!matches || user == null || !user.isEnabled()) {
            throw invalidCredentials();
        }
        Instant now = clock.instant();
        refreshTokens.deleteExpiredForUser(user.getId(), now);
        return issue(user, UUID.randomUUID().toString(), now.plus(refreshProperties.ttl()));
    }

    @Transactional
    public Optional<IssuedSession> refresh(String sessionId, String secret) {
        return lockRefresh(sessionId, secret).flatMap(locked -> {
            if (locked.token().isRotated()) {
                // Returning an empty result commits revocation before the controller responds with 401.
                locked.user().revokeTokens();
                return Optional.empty();
            }
            locked.token().markRotated();
            return Optional.of(issue(locked.user(), sessionId, locked.token().getExpiresAt()));
        });
    }

    @Transactional
    public boolean logout(String sessionId, String secret) {
        return lockRefresh(sessionId, secret).map(locked -> {
            locked.user().revokeTokens();
            return true;
        }).orElse(false);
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

    private Optional<LockedRefresh> lockRefresh(String sessionId, String secret) {
        if (sessionId == null || sessionId.length() != 36 || secret == null || secret.length() != 43) {
            return Optional.empty();
        }
        String hash = hash(secret);
        // Recheck the token under lock after taking the user lock shared by refresh, logout and status changes.
        return refreshTokens.findOwnerId(hash).flatMap(userRepository::findByIdForUpdate)
                .flatMap(user -> refreshTokens.findByHashForUpdate(hash)
                        .filter(token -> token.belongsTo(sessionId, user, clock.instant()))
                        .map(token -> new LockedRefresh(user, token)));
    }

    private IssuedSession issue(User user, String sessionId, Instant expiresAt) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokens.save(new RefreshToken(hash(secret), sessionId, user.getId(), user.getTokenVersion(), expiresAt));
        String accessToken = jwtTokenService.issue(user.getId(), user.getTokenVersion());
        LoginResponse response = new LoginResponse(accessToken, "Bearer", jwtTokenService.expiresIn(), sessionId,
                userService.toResponse(user));
        return new IssuedSession(response, secret, expiresAt);
    }

    private static String hash(String secret) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private record LockedRefresh(User user, RefreshToken token) { }

    public record IssuedSession(LoginResponse response, String refreshToken, Instant expiresAt) {
        @Override
        public String toString() {
            return "IssuedSession[redacted]";
        }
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
