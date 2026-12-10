package com.uit.se.doan2.edumate.user.service;

import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.user.domain.entity.Role;
import com.uit.se.doan2.edumate.user.domain.entity.RoleCode;
import com.uit.se.doan2.edumate.user.domain.entity.User;
import com.uit.se.doan2.edumate.user.repository.RoleRepository;
import com.uit.se.doan2.edumate.user.repository.UserRepository;

@Service
@Profile("admin-bootstrap")
public class AdminBootstrapService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapService(UserRepository userRepository, RoleRepository roleRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public boolean bootstrap(String username, String password) {
        String normalized = UsernameNormalizer.normalize(username);
        PasswordPolicy.validateNewPassword(password, password);
        User existing = userRepository.findByUsername(normalized).orElse(null);
        if (existing != null) {
            if (existing.getRoles().stream().noneMatch(role -> role.getCode() == RoleCode.ADMIN)) {
                throw new IllegalStateException("Bootstrap username is already assigned to a non-admin account");
            }
            return false;
        }
        Role administrator = roleRepository.findByCode(RoleCode.ADMIN)
                .orElseThrow(() -> new IllegalStateException("Required role seed is absent"));
        userRepository.saveAndFlush(new User(normalized, passwordEncoder.encode(password), administrator));
        return true;
    }
}
