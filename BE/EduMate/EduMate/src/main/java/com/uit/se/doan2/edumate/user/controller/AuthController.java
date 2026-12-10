package com.uit.se.doan2.edumate.user.controller;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.uit.se.doan2.edumate.security.CurrentUser;
import com.uit.se.doan2.edumate.user.domain.dto.request.LoginRequest;
import com.uit.se.doan2.edumate.user.domain.dto.request.RegisterRequest;
import com.uit.se.doan2.edumate.user.domain.dto.response.LoginResponse;
import com.uit.se.doan2.edumate.user.domain.dto.response.UserResponse;
import com.uit.se.doan2.edumate.user.service.AuthService;
import com.uit.se.doan2.edumate.user.service.UserService;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final UserService userService;
    private final AuthService authService;

    public AuthController(UserService userService, AuthService authService) {
        this.userService = userService;
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(userService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(authService.login(request));
    }

    @GetMapping("/account")
    public ResponseEntity<UserResponse> account(@AuthenticationPrincipal CurrentUser principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(userService.getAccount(principal.id()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal CurrentUser principal) {
        authService.logout(principal);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
