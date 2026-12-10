package com.uit.se.doan2.edumate.user.service;

import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;

import com.uit.se.doan2.edumate.common.error.AppException;

public final class PasswordPolicy {
    private PasswordPolicy() { }

    public static void validateNewPassword(String password, String confirmation) {
        if (password == null || password.isBlank() || password.length() < 12
                || !isBcryptLength(password) || !password.equals(confirmation)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "PASSWORD_INVALID", "Password does not meet requirements");
        }
    }

    public static boolean isBcryptLength(String password) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
