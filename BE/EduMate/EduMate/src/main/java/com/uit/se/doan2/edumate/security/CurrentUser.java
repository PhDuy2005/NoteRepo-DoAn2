package com.uit.se.doan2.edumate.security;

public record CurrentUser(Long id, String username, long tokenVersion) {
}
