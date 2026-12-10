package com.preen.preen_backend.auth.event;

import com.preen.preen_backend.auth.repository.UserPersonalInfoRepository;
import com.preen.preen_backend.auth.service.EmailCryptoService;
import com.preen.preen_backend.auth.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 커밋이 끝난 뒤 보안 알림 메일을 보냅니다. 메일이 실패해도 변경은 그대로 두고 로그만 남깁니다.
@Slf4j
@Component
@RequiredArgsConstructor
public class SecurityNoticeListener {
    private final UserPersonalInfoRepository personalInfo;
    private final EmailCryptoService emailCrypto;
    private final EmailService emailService;

    // 회원 이메일로 변경 내용을 알립니다.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(SecurityNoticeEvent event) {
        try {
            personalInfo.findById(event.userId())
                    .filter(info -> info.getEmail() != null)
                    .ifPresent(info -> emailService.sendSecurityNotice(
                            emailCrypto.decrypt(info.getEmail()), event.kind()));
        } catch (RuntimeException exception) {
            log.warn("보안 알림 메일 발송 실패: userId={}, kind={}", event.userId(), event.kind());
        }
    }
}
