package com.uit.se.doan2.edumate.user.service;

import java.util.List;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.common.contract.PageResponse;
import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.user.domain.dto.request.RegisterRequest;
import com.uit.se.doan2.edumate.user.domain.dto.response.UserResponse;
import com.uit.se.doan2.edumate.user.domain.entity.Role;
import com.uit.se.doan2.edumate.user.domain.entity.RoleCode;
import com.uit.se.doan2.edumate.user.domain.entity.User;
import com.uit.se.doan2.edumate.user.repository.RoleRepository;
import com.uit.se.doan2.edumate.user.repository.UserRepository;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, RoleRepository roleRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        String username = UsernameNormalizer.normalize(request.username());
        PasswordPolicy.validateNewPassword(request.password(), request.confirmPassword());
        if (userRepository.existsByUsername(username)) {
            throw usernameTaken();
        }
        Role role = roleRepository.findByCode(RoleCode.USER).orElseThrow();
        User user = new User(username, passwordEncoder.encode(request.password()), role);
        return toResponse(saveUniqueUser(user));
    }

    @Transactional(readOnly = true)
    public UserResponse getAccount(Long id) {
        User user = userRepository.findWithRolesById(id).orElseThrow(UserService::unauthenticated);
        if (!user.isEnabled()) {
            throw unauthenticated();
        }
        return toResponse(user);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> list(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed");
        }
        Page<User> users = userRepository.findAll(PageRequest.of(page, size, Sort.by("id").ascending()));
        List<UserResponse> items = users.getContent().stream().map(this::toResponse).toList();
        return new PageResponse<>(items, page, size, users.getTotalElements(), users.getTotalPages());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public UserResponse getById(Long id) {
        validateId(id);
        return toResponse(userRepository.findWithRolesById(id).orElseThrow(UserService::notFound));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public UserResponse setEnabled(Long id, boolean enabled) {
        validateId(id);
        User user = userRepository.findByIdForUpdate(id).orElseThrow(UserService::notFound);
        if (user.getRoles().stream().anyMatch(role -> role.getCode() == RoleCode.ADMIN)) {
            throw new AppException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Access denied");
        }
        user.setEnabled(enabled);
        userRepository.flush();
        return toResponse(user);
    }

    public UserResponse toResponse(User user) {
        List<String> roles = user.getRoles().stream().map(role -> role.getCode().name()).sorted().toList();
        return new UserResponse(user.getId(), user.getUsername(), user.isEnabled(), roles,
                user.getCreatedAt(), user.getUpdatedAt());
    }

    private User saveUniqueUser(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            if (isUsernameConstraint(exception)) {
                throw usernameTaken();
            }
            throw exception;
        }
    }

    private static boolean isUsernameConstraint(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException constraint
                    && constraint.getConstraintName() != null) {
                String name = constraint.getConstraintName();
                return "uk_app_user_username".equals(name) || "app_user.uk_app_user_username".equals(name);
            }
        }
        return false;
    }

    private static void validateId(Long id) {
        if (id == null || id <= 0) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed");
        }
    }

    private static AppException usernameTaken() {
        return new AppException(HttpStatus.CONFLICT, "USERNAME_TAKEN", "Username is already taken");
    }

    private static AppException notFound() {
        return new AppException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found");
    }

    private static AppException unauthenticated() {
        return new AppException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication required");
    }
}
