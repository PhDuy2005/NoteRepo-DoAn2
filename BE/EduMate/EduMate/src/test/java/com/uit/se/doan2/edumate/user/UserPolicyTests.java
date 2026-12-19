package com.uit.se.doan2.edumate.user;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.user.domain.dto.request.LoginRequest;
import com.uit.se.doan2.edumate.user.domain.dto.request.RegisterRequest;
import com.uit.se.doan2.edumate.user.domain.dto.response.LoginResponse;
import com.uit.se.doan2.edumate.user.domain.entity.Role;
import com.uit.se.doan2.edumate.user.domain.entity.RoleCode;
import com.uit.se.doan2.edumate.user.domain.entity.User;
import com.uit.se.doan2.edumate.user.service.PasswordPolicy;
import com.uit.se.doan2.edumate.user.service.UsernameNormalizer;

class UserPolicyTests {
    private static final String PASSWORD = "policy-only-password";

    @Test
    void normalizesCaseAndSurroundingWhitespace() {
        assertEquals("demo_user-1.2", UsernameNormalizer.normalize(" \tDEMO_User-1.2\n"));
        assertEquals("a".repeat(50), UsernameNormalizer.normalize("A".repeat(50)));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"ab", " spaces inside ", "_user", "user@host", "nguyễn", "   "})
    void rejectsInvalidUsernameWithoutEchoingInput(String username) {
        AppException exception = assertThrows(AppException.class, () -> UsernameNormalizer.normalize(username));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        assertEquals("VALIDATION_FAILED", exception.getCode());
        assertEquals("Request validation failed", exception.getMessage());
    }

    @Test
    void rejectsUsernameLongerThanDatabaseColumn() {
        assertThrows(AppException.class, () -> UsernameNormalizer.normalize("a".repeat(51)));
    }

    @Test
    void enforcesUtf8BytesWithoutTrimmingOrNormalizingPassword() {
        String maximumUtf8 = "é".repeat(36);
        String excessiveUtf8 = "é".repeat(37);
        assertDoesNotThrow(() -> PasswordPolicy.validateNewPassword(maximumUtf8, maximumUtf8));
        assertFalse(PasswordPolicy.isBcryptLength(excessiveUtf8));
        AppException exception = assertThrows(AppException.class,
                () -> PasswordPolicy.validateNewPassword(excessiveUtf8, excessiveUtf8));
        assertEquals("PASSWORD_INVALID", exception.getCode());
        assertThrows(AppException.class, () -> PasswordPolicy.validateNewPassword(PASSWORD, " " + PASSWORD));
        assertThrows(AppException.class,
                () -> PasswordPolicy.validateNewPassword(PASSWORD, PASSWORD.toUpperCase(java.util.Locale.ROOT)));
        assertDoesNotThrow(() -> PasswordPolicy.validateNewPassword(" " + PASSWORD, " " + PASSWORD));
    }

    @Test
    void enforcesNewPasswordMinimumAndBcryptMaximum() {
        assertThrows(AppException.class, () -> PasswordPolicy.validateNewPassword("a".repeat(11), "a".repeat(11)));
        assertThrows(AppException.class, () -> PasswordPolicy.validateNewPassword(" ".repeat(12), " ".repeat(12)));
        assertThrows(AppException.class, () -> PasswordPolicy.validateNewPassword(null, null));
        assertDoesNotThrow(() -> PasswordPolicy.validateNewPassword("a".repeat(12), "a".repeat(12)));
        assertDoesNotThrow(() -> PasswordPolicy.validateNewPassword("a".repeat(72), "a".repeat(72)));
        assertFalse(PasswordPolicy.isBcryptLength(null));
        assertFalse(PasswordPolicy.isBcryptLength("a".repeat(73)));
    }

    @Test
    void statusTransitionsRevokeTokensAndNoOpPreservesVersion() {
        User user = new User("ordinary_user", "opaque-hash", mock(Role.class));
        assertTrue(user.isEnabled());
        assertEquals(0L, user.getTokenVersion());
        user.setEnabled(true);
        assertEquals(0L, user.getTokenVersion());
        user.setEnabled(false);
        assertFalse(user.isEnabled());
        assertEquals(1L, user.getTokenVersion());
        user.setEnabled(false);
        assertEquals(1L, user.getTokenVersion());
        user.setEnabled(true);
        assertTrue(user.isEnabled());
        assertEquals(2L, user.getTokenVersion());
        user.revokeTokens();
        assertEquals(3L, user.getTokenVersion());
    }

    @Test
    void callersCannotMutateSharedRolesThroughAccessor() {
        User user = new User("ordinary_user", "opaque-hash", mock(Role.class));
        assertThrows(UnsupportedOperationException.class, () -> user.getRoles().clear());
        assertEquals(1, user.getRoles().size());
        assertEquals("ROLE_ADMIN", RoleCode.ADMIN.authority());
        assertEquals("ROLE_USER", RoleCode.USER.authority());
    }

    @Test
    void sensitiveRecordsNeverIncludeCredentialsOrTokensInToString() {
        RegisterRequest registration = new RegisterRequest("ordinary_user", PASSWORD, PASSWORD);
        LoginRequest login = new LoginRequest("ordinary_user", PASSWORD);
        LoginResponse response = new LoginResponse("sensitive-access-token", "Bearer", 900L, "session-id", null);
        assertEquals("RegisterRequest[redacted]", registration.toString());
        assertEquals("LoginRequest[redacted]", login.toString());
        assertEquals("LoginResponse[redacted]", response.toString());
    }
}
