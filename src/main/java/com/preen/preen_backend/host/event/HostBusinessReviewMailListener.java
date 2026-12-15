package com.preen.preen_backend.host.event;


import com.preen.preen_backend.auth.service.EmailService;
import com.preen.preen_backend.auth.service.UserEmailQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 사업자 심사 결과를 호스트에게 메일로 알린다. */

@Slf4j
@Component
@RequiredArgsConstructor
public class HostBusinessReviewMailListener {

    private final UserEmailQueryService userEmailQueryService;
    private final EmailService emailService;

    /**승인 반려가 DB에 저장된 뒤에만 보낸다. 메일이 실패해도 심사 결과는 그대로 두고 로그만 남긴다. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(HostBusinessReviewedEvent event){
        try{
            userEmailQueryService.findEmail(event.hostUserId())
                    .ifPresent(email -> emailService.sendHostReviewResult(email, event.approved(), event.rejectReason()));
        } catch (RuntimeException e){
            log.warn("사업자 심사 결과 메일 발송 실패: hostUserId={}", event.hostUserId(), e);
        }
    }
}
