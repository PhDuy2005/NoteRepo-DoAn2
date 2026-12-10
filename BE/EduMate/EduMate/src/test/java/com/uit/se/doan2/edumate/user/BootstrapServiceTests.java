package com.uit.se.doan2.edumate.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.user.domain.entity.Role;
import com.uit.se.doan2.edumate.user.domain.entity.RoleCode;
import com.uit.se.doan2.edumate.user.domain.entity.User;
import com.uit.se.doan2.edumate.user.repository.RoleRepository;
import com.uit.se.doan2.edumate.user.repository.UserRepository;
import com.uit.se.doan2.edumate.user.service.AdminBootstrapService;

class BootstrapServiceTests {
    private static final String USERNAME = "bootstrap_admin";
    private static final String PASSWORD = "bootstrap-test-password";
    private UserRepository userRepository;
    private RoleRepository roleRepository;
    private PasswordEncoder passwordEncoder;
    private AdminBootstrapService service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        roleRepository = mock(RoleRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        service = new AdminBootstrapService(userRepository, roleRepository, passwordEncoder);
    }

    @Test
    void createsNormalizedAdminWithEncodedPasswordAndAdminRoleOnly() {
        Role admin = role(RoleCode.ADMIN);
        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.empty());
        when(roleRepository.findByCode(RoleCode.ADMIN)).thenReturn(Optional.of(admin));
        when(passwordEncoder.encode(PASSWORD)).thenReturn("encoded-password");

        assertTrue(service.bootstrap(" BOOTSTRAP_Admin ", PASSWORD));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(saved.capture());
        User user = saved.getValue();
        assertEquals(USERNAME, user.getUsername());
        assertEquals("encoded-password", user.getPasswordHash());
        assertTrue(user.isEnabled());
        assertEquals(0L, user.getTokenVersion());
        assertEquals(1, user.getRoles().size());
        assertSame(admin, user.getRoles().iterator().next());
    }

    @Test
    void existingAdminRerunPreservesPasswordStatusAndTokenVersion() {
        User existing = new User(USERNAME, "original-hash", role(RoleCode.ADMIN));
        existing.setEnabled(false);
        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(existing));

        assertFalse(service.bootstrap(USERNAME, PASSWORD));

        assertEquals("original-hash", existing.getPasswordHash());
        assertFalse(existing.isEnabled());
        assertEquals(1L, existing.getTokenVersion());
        verify(userRepository, never()).saveAndFlush(any(User.class));
        verifyNoInteractions(passwordEncoder, roleRepository);
    }

    @Test
    void existingNormalUserIsNeverElevatedOrReplaced() {
        User existing = new User(USERNAME, "original-hash", role(RoleCode.USER));
        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(existing));

        assertThrows(IllegalStateException.class, () -> service.bootstrap(USERNAME, PASSWORD));

        assertEquals("original-hash", existing.getPasswordHash());
        assertTrue(existing.isEnabled());
        assertEquals(0L, existing.getTokenVersion());
        assertEquals(RoleCode.USER, existing.getRoles().iterator().next().getCode());
        verify(userRepository, never()).saveAndFlush(any(User.class));
        verifyNoInteractions(passwordEncoder, roleRepository);
    }

    @Test
    void rejectsInvalidPasswordBeforeAnyPersistenceOperation() {
        assertThrows(AppException.class, () -> service.bootstrap(USERNAME, "short"));
        verifyNoInteractions(userRepository, roleRepository, passwordEncoder);
    }

    @Test
    void missingSeedRoleFailsClosedBeforeSavingUser() {
        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.empty());
        when(roleRepository.findByCode(RoleCode.ADMIN)).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> service.bootstrap(USERNAME, PASSWORD));

        verify(userRepository, never()).saveAndFlush(any(User.class));
        verifyNoInteractions(passwordEncoder);
    }

    private static Role role(RoleCode code) {
        Role role = mock(Role.class);
        when(role.getCode()).thenReturn(code);
        return role;
    }
}
