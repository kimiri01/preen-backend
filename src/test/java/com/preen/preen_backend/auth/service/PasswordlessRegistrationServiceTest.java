package com.preen.preen_backend.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.auth.dto.PasswordlessRegisterResponse;
import com.preen.preen_backend.auth.entity.User;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.repository.UserRepository;
import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 패스워드리스 등록·해지(PasswordlessRegistrationService) 단위 테스트 */
class PasswordlessRegistrationServiceTest {

    private static final long USER_ID = 7L;

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordlessX1280Service x1280 = mock(PasswordlessX1280Service.class);
    private final AuthenticatedUser principal = new AuthenticatedUser(USER_ID, UserRole.GUEST, "session-1");
    private final User user = mock(User.class);
    private PasswordlessRegistrationService service;

    @BeforeEach
    void setUp() {
        service = new PasswordlessRegistrationService(users, x1280);
        when(user.getId()).thenReturn(USER_ID);
        when(user.isActive()).thenReturn(true);
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
    }

    @Test
    @DisplayName("미등록 회원은 등록하고 QR 정보를 돌려준다")
    void register() {
        PasswordlessRegisterResponse qr = new PasswordlessRegisterResponse("qr", "corp", "key", 180, "url");
        when(x1280.isRegistered(USER_ID)).thenReturn(false);
        when(x1280.register(USER_ID)).thenReturn(qr);

        assertSame(qr, service.register(principal));
    }

    @Test
    @DisplayName("이미 등록된 회원은 다시 등록하지 않는다")
    void registerTwice() {
        when(x1280.isRegistered(USER_ID)).thenReturn(true);

        BusinessException error = assertThrows(BusinessException.class, () -> service.register(principal));
        assertEquals(AuthErrorCode.PASSWORDLESS_ALREADY_REGISTERED, error.getErrorCode());
        verify(x1280, never()).register(anyLong());
    }

    @Test
    @DisplayName("DB에 없거나 탈퇴한 회원은 등록·해지할 수 없다")
    void inactiveUser() {
        when(user.isActive()).thenReturn(false);

        assertThrows(BusinessException.class, () -> service.register(principal));
        assertThrows(BusinessException.class, () -> service.unregister(principal));
        verify(x1280, never()).register(anyLong());
        verify(x1280, never()).withdraw(anyLong());
    }

    @Test
    @DisplayName("등록된 회원은 해지한다")
    void unregister() {
        when(x1280.isRegistered(USER_ID)).thenReturn(true);

        service.unregister(principal);

        verify(x1280).withdraw(USER_ID);
    }

    @Test
    @DisplayName("미등록 회원은 해지할 수 없다")
    void unregisterNotRegistered() {
        when(x1280.isRegistered(USER_ID)).thenReturn(false);

        BusinessException error = assertThrows(BusinessException.class, () -> service.unregister(principal));
        assertEquals(AuthErrorCode.PASSWORDLESS_NOT_REGISTERED, error.getErrorCode());
        verify(x1280, never()).withdraw(anyLong());
    }
}
