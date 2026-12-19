package com.uit.se.doan2.edumate.user.controller;

import java.time.Clock;
import java.time.Duration;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.security.CurrentUser;
import com.uit.se.doan2.edumate.security.RefreshTokenProperties;
import com.uit.se.doan2.edumate.user.domain.dto.request.LoginRequest;
import com.uit.se.doan2.edumate.user.domain.dto.request.RegisterRequest;
import com.uit.se.doan2.edumate.user.domain.dto.response.LoginResponse;
import com.uit.se.doan2.edumate.user.domain.dto.response.UserResponse;
import com.uit.se.doan2.edumate.user.service.AuthService;
import com.uit.se.doan2.edumate.user.service.UserService;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    public static final String SESSION_HEADER = "X-Edumate-Session";
    private static final String REFRESH_COOKIE = "edumate_refresh";
    private static final String AUTH_PATH = "/api/v1/auth";
    private final UserService userService;
    private final AuthService authService;
    private final RefreshTokenProperties refreshProperties;
    private final Clock clock;

    public AuthController(UserService userService, AuthService authService, RefreshTokenProperties refreshProperties,
            Clock clock) {
        this.userService = userService;
        this.authService = authService;
        this.refreshProperties = refreshProperties;
        this.clock = clock;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(userService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return sessionResponse(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(
            @RequestHeader(name = SESSION_HEADER, required = false) String sessionId,
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        var session = authService.refresh(sessionId, refreshToken).orElseThrow(AuthController::unauthenticated);
        return sessionResponse(session);
    }

    @GetMapping("/account")
    public ResponseEntity<UserResponse> account(@AuthenticationPrincipal CurrentUser principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(userService.getAccount(principal.id()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal CurrentUser principal,
            @RequestHeader(name = SESSION_HEADER, required = false) String sessionId,
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        var response = ResponseEntity.noContent().cacheControl(CacheControl.noStore());
        if (principal != null) {
            authService.logout(principal);
        } else if (authService.logout(sessionId, refreshToken)) {
            response.header(HttpHeaders.SET_COOKIE, cookie("", 0));
        } else {
            throw unauthenticated();
        }
        return response.build();
    }

    private ResponseEntity<LoginResponse> sessionResponse(AuthService.IssuedSession session) {
        long maxAge = Math.max(0, Duration.between(clock.instant(), session.expiresAt()).toSeconds());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), maxAge))
                .body(session.response());
    }

    private String cookie(String value, long maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .path(AUTH_PATH).httpOnly(true).secure(refreshProperties.secureCookie())
                .sameSite("Strict").maxAge(maxAge).build().toString();
    }

    private static AppException unauthenticated() {
        return new AppException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication required");
    }
}
