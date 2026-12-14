package com.preen.preen_backend.auth.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.preen.preen_backend.auth.config.PasswordlessProperties;
import com.preen.preen_backend.auth.dto.PasswordlessLoginStatus;
import com.preen.preen_backend.auth.dto.PasswordlessRegisterResponse;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.common.exception.BusinessException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * 패스워드리스(X1280) 서빙 API를 호출한다. 서버 주소는 app.auth.passwordless.base-url에서 읽는다.
 * 모든 팀이 같은 인증 서버를 쓰므로, 회원 ID 앞에 항상 "preen_"을 붙여 보낸다 (DB의 회원 ID는 그대로 둔다).
 * 회원 존재·등록 여부·로그인 여부 검사는 이 클래스를 부르는 쪽(PasswordlessRegistrationService, PasswordlessLoginService)에서 한다.
 */
@Slf4j
@Service
public class PasswordlessX1280Service {

    static final String USER_ID_PREFIX = "preen_";
    static final String STATUS_PATH = "/api/passwordless/status";
    static final String REGISTER_PATH = "/api/passwordless/register";
    static final String LOGIN_TRIGGER_PATH = "/api/passwordless/login-trigger";
    static final String RESULT_PATH = "/api/passwordless/result";
    static final String CANCEL_PATH = "/api/passwordless/cancel";
    static final String WITHDRAWAL_PATH = "/api/passwordless/withdrawal";

    // 로그인 요청의 유효 시간이 지나 거래가 사라졌을 때(no transaction error) 돌아오는 코드
    private static final String EXPIRED_CODE = "000.1";

    private final RestClient restClient;
    private final PasswordlessProperties properties;

    public PasswordlessX1280Service(PasswordlessProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
        this.properties = properties;
    }

    // 사용자 확인: 패스워드리스 인증에 등록된 회원인지 확인합니다.
    public boolean isRegistered(long userId) {
        StatusData data = requireData(get(STATUS_PATH + "?userId={userId}",
                new ParameterizedTypeReference<>() {}, serviceUserId(userId)));
        return Boolean.TRUE.equals(data.exist());
    }

    // 사용자 등록: 앱으로 스캔할 QR 코드와 등록 정보를 받습니다.
    public PasswordlessRegisterResponse register(long userId) {
        return requireData(post(REGISTER_PATH + "?userId={userId}",
                new ParameterizedTypeReference<>() {}, serviceUserId(userId)));
    }

    // 로그인 인증 요청: 회원의 모바일 앱으로 승인 요청(푸시)을 보냅니다.
    public LoginTicket requestLogin(long userId, String clientIp) {
        LoginTicket ticket = requireData(post(LOGIN_TRIGGER_PATH + "?userId={userId}&ip={ip}",
                new ParameterizedTypeReference<>() {}, serviceUserId(userId), clientIp));
        boolean hasSessionId = ticket.sessionId() != null && !ticket.sessionId().isBlank();
        if (!hasSessionId) {
            log.warn("패스워드리스 로그인 요청 응답에 sessionId가 없습니다.");
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_UNAVAILABLE);
        }
        return ticket;
    }

    // 인증 결과 확인: auth가 "Y"일 때만 승인입니다. hash는 대기 중에도 채워지므로 판단에 쓰지 않습니다.
    public PasswordlessLoginStatus getLoginStatus(long userId, String sessionId) {
        Envelope<ResultData> response = get(RESULT_PATH + "?userId={userId}&sessionId={sessionId}",
                new ParameterizedTypeReference<>() {}, serviceUserId(userId), sessionId);

        boolean isExpired = !Boolean.TRUE.equals(response.result()) && EXPIRED_CODE.equals(response.code());
        if (isExpired) {
            return PasswordlessLoginStatus.EXPIRED;
        }
        return PasswordlessLoginStatus.fromAuth(requireData(response).auth());
    }

    // 인증 취소: 진행 중인 로그인 인증 요청을 취소합니다.
    public void cancel(long userId, String sessionId) {
        requireSuccess(post(CANCEL_PATH + "?userId={userId}&sessionId={sessionId}",
                new ParameterizedTypeReference<Envelope<Map<String, Object>>>() {}, serviceUserId(userId), sessionId));
    }

    // 사용자 탈퇴: 패스워드리스 등록을 해제합니다.
    public void withdraw(long userId) {
        requireSuccess(post(WITHDRAWAL_PATH + "?userId={userId}",
                new ParameterizedTypeReference<Envelope<Map<String, Object>>>() {}, serviceUserId(userId)));
    }

    // 다른 팀 회원과 겹치지 않도록 인증 서버에 보낼 회원 ID 앞에 서비스 prefix를 붙입니다.
    static String serviceUserId(long userId) {
        return USER_ID_PREFIX + userId;
    }

    private <T> Envelope<T> get(String uri, ParameterizedTypeReference<Envelope<T>> type, Object... variables) {
        try {
            return requireBody(restClient.get()
                    .uri(properties.baseUrl() + uri, variables)
                    .retrieve()
                    .body(type));
        } catch (RestClientException error) {
            log.warn("패스워드리스 서버 호출 실패: GET {} ({})", uri, error.getMessage());
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_UNAVAILABLE);
        }
    }

    private <T> Envelope<T> post(String uri, ParameterizedTypeReference<Envelope<T>> type, Object... variables) {
        try {
            return requireBody(restClient.post()
                    .uri(properties.baseUrl() + uri, variables)
                    .retrieve()
                    .body(type));
        } catch (RestClientException error) {
            log.warn("패스워드리스 서버 호출 실패: POST {} ({})", uri, error.getMessage());
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_UNAVAILABLE);
        }
    }

    private static <T> Envelope<T> requireBody(Envelope<T> response) {
        if (response == null) {
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_UNAVAILABLE);
        }
        return response;
    }

    // result가 true가 아니면 인증 서버가 요청을 거절한 것으로 봅니다.
    private static void requireSuccess(Envelope<?> response) {
        if (!Boolean.TRUE.equals(response.result())) {
            log.warn("패스워드리스 요청 거절: code={}, msg={}", response.code(), response.msg());
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_REQUEST_FAILED);
        }
    }

    private static <T> T requireData(Envelope<T> response) {
        requireSuccess(response);
        if (response.data() == null) {
            log.warn("패스워드리스 응답에 data가 없습니다: code={}, msg={}", response.code(), response.msg());
            throw new BusinessException(AuthErrorCode.PASSWORDLESS_UNAVAILABLE);
        }
        return response.data();
    }

    // 로그인 요청 결과 중 서비스에서 쓰는 값 (pushConnectorUrl·pushConnectorToken은 쓰지 않습니다)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LoginTicket(String sessionId, String servicePassword, Integer term) {
        @Override
        public String toString() {
            return "LoginTicket[redacted]";
        }
    }

    // 인증 서버의 공통 응답 형식 {result, msg, code, data}
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope<T>(Boolean result, String msg, String code, T data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StatusData(Boolean exist) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ResultData(String auth) {}
}
