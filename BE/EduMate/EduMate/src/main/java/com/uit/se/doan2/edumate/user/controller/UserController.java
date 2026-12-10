package com.uit.se.doan2.edumate.user.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.uit.se.doan2.edumate.common.contract.PageResponse;
import com.uit.se.doan2.edumate.user.domain.dto.request.UpdateUserStatusRequest;
import com.uit.se.doan2.edumate.user.domain.dto.response.UserResponse;
import com.uit.se.doan2.edumate.user.service.UserService;

@RestController
@RequestMapping("/api/v1/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public PageResponse<UserResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return userService.list(page, size);
    }

    @GetMapping("/{id}")
    public UserResponse getById(@PathVariable @Positive Long id) {
        return userService.getById(id);
    }

    @PatchMapping("/{id}/status")
    public UserResponse setEnabled(@PathVariable @Positive Long id,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        return userService.setEnabled(id, request.enabled());
    }
}
