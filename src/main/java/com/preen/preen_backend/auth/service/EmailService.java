package com.preen.preen_backend.auth.service;

import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import com.preen.preen_backend.auth.config.AuthProperties;
import com.preen.preen_backend.auth.event.SecurityNoticeEvent;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

// SMTP 메일 서버를 통해 인증번호와 비밀번호 재설정 링크를 발송합니다.
@Service
@RequiredArgsConstructor
public class EmailService {
    private final JavaMailSender sender;
    private final AuthProperties properties;

    @Value("${app.auth.password-reset-page-url}")
    private String passwordResetPageUrl;

    // 인증번호와 유효 시간을 이메일로 발송하고 발송 실패를 업무 오류로 전달합니다.
    public void sendVerification(String email, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.mailFrom());
        message.setTo(email);
        message.setSubject("[PREEN] 회원가입 이메일 인증번호");
        message.setText("인증번호는 " + code + "입니다. "
                + properties.codeExpiration().toMinutes() + "분 이내에 입력해 주세요.");
        send(message);
    }

    // 메일에서 바로 재설정 화면을 열 수 있도록 HTML 링크를 보냅니다.
    public void sendPasswordReset(String email, String token, long expiresInMinutes) {
        String link = HtmlUtils.htmlEscape(passwordResetPageUrl + "?token=" + token);

        try {
            MimeMessageHelper message = new MimeMessageHelper(sender.createMimeMessage(), "UTF-8");
            message.setFrom(properties.mailFrom());
            message.setTo(email);
            message.setSubject("[PREEN] 비밀번호 재설정 안내");
            message.setText("""
                    <p>아래 링크에서 새 비밀번호를 설정해 주세요.</p>
                    <p><a href="%s">비밀번호 재설정</a></p>
                    <p>링크는 %d분 동안 유효합니다.<br>
                    본인이 요청하지 않았다면 이 메일을 무시해 주세요.</p>
                    """.formatted(link, expiresInMinutes), true);
            sender.send(message.getMimeMessage());
        } catch (MessagingException | MailException exception) {
            throw new BusinessException(AuthErrorCode.MAIL_SEND_FAILED);
        }
    }

    //호스트 사업자 심사 결과(승인, 반려)를 알립니다.
    public void sendHostReviewResult(String email, boolean approved, String rejectReason){
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.mailFrom());
        message.setTo(email);
        if (approved) {
            message.setSubject("[PREEN] 호스트 사업자 등록 승인 안내");
            message.setText("""
                    사업자 등록이 승인되었습니다.
                    호스트 권한을 적용하려면 로그아웃한 뒤 다시 로그인해 주세요.
                    다시 로그인하면 호스트 센터에서 숙소를 등록할 수 있습니다.""");
        } else {
            message.setSubject("[PREEN] 호스트 사업자 등록 심사 결과 안내");
            message.setText("""
                    사업자 등록 신청이 반려되었습니다.
                    반려 사유: %s
                    내용을 확인한 뒤 다시 신청해 주세요.""".formatted(rejectReason));
        }
        send(message);
    }

    // 비밀번호·앱 승인 로그인 변경을 알리고, 본인이 아니면 비밀번호 재설정을 안내합니다.
    public void sendSecurityNotice(String email, SecurityNoticeEvent.Kind kind) {
        String change = switch (kind) {
            case PASSWORDLESS_REGISTERED -> "앱 승인 로그인이 등록되었습니다. 이제 비밀번호로는 로그인할 수 없습니다.";
            case PASSWORDLESS_WITHDRAWN -> "앱 승인 로그인이 해지되고 새 비밀번호가 설정되었습니다.";
            case PASSWORD_RESET -> "비밀번호가 재설정되었습니다.";
        };
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.mailFrom());
        message.setTo(email);
        message.setSubject("[PREEN] 계정 보안 정보 변경 안내");
        message.setText(change + "\n본인이 한 변경이 아니라면 바로 비밀번호를 재설정해 주세요: "
                + passwordResetPageUrl + "/request");
        send(message);
    }

    private void send(SimpleMailMessage message) {
        try {
            sender.send(message);
        } catch (MailException exception) {
            throw new BusinessException(AuthErrorCode.MAIL_SEND_FAILED);
        }
    }
}
