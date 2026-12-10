package com.uit.se.doan2.edumate.user.domain.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(max = 100) String username,
        @NotBlank @Size(min = 12, max = 72) String password,
        @NotBlank @Size(min = 12, max = 72) String confirmPassword) {
    @Override
    public String toString() {
        return "RegisterRequest[redacted]";
    }
}
