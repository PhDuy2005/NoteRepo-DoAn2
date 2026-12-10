package com.uit.se.doan2.edumate.user.domain.dto.response;

public record LoginResponse(String accessToken, String tokenType, long expiresIn, UserResponse user) {
    @Override
    public String toString() {
        return "LoginResponse[redacted]";
    }
}
