package com.uit.se.doan2.edumate.user.domain.dto.response;

import java.time.Instant;
import java.util.List;

public record UserResponse(Long id, String username, boolean enabled,
        List<String> roles, Instant createdAt, Instant updatedAt) { }
