package com.preen.preen_backend.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.preen.preen_backend.auth.entity.UserCredentials;
import com.preen.preen_backend.auth.event.SecurityNoticeEvent;
import com.preen.preen_backend.auth.repository.RedisLoginSessionRepository;
import com.preen.preen_backend.auth.repository.UserCredentialsRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 비밀번호 변경과 Passwordless 상태 기록(CredentialChangeService) 단위 테스트 */
class CredentialChangeServiceTest {

    private static final long USER_ID = 7L;
    private static final Instant NOW = Instant.parse("2026-12-07T01:00:00Z");

    private final UserCredentialsRepository credentials = mock(UserCredentialsRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final RedisLoginSessionRepository sessions = mock(RedisLoginSessionRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private CredentialChangeService service;
    private UserCredentials accountCredentials;

    @BeforeEach
    void setUp() {
        service = new CredentialChangeService(credentials, passwordEncoder, sessions, events, clock);
        accountCredentials = UserCredentials.create(USER_ID, "old-hash", NOW.minusSeconds(3600));
        when(credentials.findForUpdate(USER_ID)).thenReturn(Optional.of(accountCredentials));
        when(passwordEncoder.encode(anyString())).thenReturn("new-hash");
    }

    @Test
    @DisplayName("PENDING이면 비밀번호를 난수화하고 COMPLETED로 바꾼다")
    void changeToRandomFromPending() {
        accountCredentials.startPasswordless();

        assertTrue(service.changeToRandom(USER_ID, SecurityNoticeEvent.Kind.PASSWORDLESS_REGISTERED));

        assertTrue(accountCredentials.isPasswordlessCompleted());
        assertEquals("new-hash", accountCredentials.getPasswordHash());
        verify(sessions).deleteByUserId(USER_ID);
        verify(events).publishEvent(any(SecurityNoticeEvent.class));
    }

    @Test
    @DisplayName("이미 COMPLETED면 비밀번호를 다시 바꾸지 않는다")
    void changeToRandomTwice() {
        accountCredentials.completePasswordless();

        assertFalse(service.changeToRandom(USER_ID, SecurityNoticeEvent.Kind.PASSWORDLESS_REGISTERED));

        assertEquals("old-hash", accountCredentials.getPasswordHash());
        verify(sessions, never()).deleteByUserId(USER_ID);
    }

    @Test
    @DisplayName("새 비밀번호로 바꾸면(해지) NONE으로 되돌린다")
    void changeClearsPasswordless() {
        accountCredentials.completePasswordless();

        service.change(USER_ID, "NewPass123!", SecurityNoticeEvent.Kind.PASSWORDLESS_WITHDRAWN);

        assertFalse(accountCredentials.isPasswordlessCompleted());
        assertFalse(accountCredentials.isPasswordlessPending());
    }

    @Test
    @DisplayName("등록을 시작하면 PENDING으로 표시한다")
    void startPasswordless() {
        service.startPasswordless(USER_ID);

        assertTrue(accountCredentials.isPasswordlessPending());
    }
}
