package com.uit.se.doan2.edumate.user.service;

import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;

import com.uit.se.doan2.edumate.common.error.AppException;

public final class UsernameNormalizer {
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9][a-z0-9._-]{2,49}");

    private UsernameNormalizer() { }

    public static String normalize(String value) {
        String normalized = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        if (!USERNAME.matcher(normalized).matches()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed");
        }
        return normalized;
    }
}
