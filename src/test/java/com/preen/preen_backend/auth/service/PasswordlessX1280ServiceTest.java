package com.preen.preen_backend.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.preen.preen_backend.auth.config.PasswordlessProperties;
import com.preen.preen_backend.auth.dto.PasswordlessLoginStatus;
import com.preen.preen_backend.auth.dto.PasswordlessRegisterResponse;
import com.preen.preen_backend.auth.exception.AuthErrorCode;
import com.preen.preen_backend.auth.service.PasswordlessX1280Service.LoginTicket;
import com.preen.preen_backend.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** 패스워드리스 서빙 API 호출(PasswordlessX1280Service) 단위 테스트. 실제 인증 서버는 호출하지 않는다. */
class PasswordlessX1280ServiceTest {

    private static final String BASE_URL = "http://passwordless.test:8080";

    private MockRestServiceServer server;
    private PasswordlessX1280Service service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new PasswordlessX1280Service(new PasswordlessProperties(BASE_URL));
        ReflectionTestUtils.setField(service, "restClient", builder.build());
    }

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    private void respond(HttpMethod httpMethod, String pathAndQuery, String json) {
        server.expect(requestTo(BASE_URL + pathAndQuery))
                .andExpect(method(httpMethod))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    @Test
    @DisplayName("모든 요청의 회원 ID 앞에 preen_ prefix를 붙인다")
    void addsServicePrefixToUserId() {
        respond(HttpMethod.GET, "/api/passwordless/status?userId=preen_7", """
                {"result": true, "msg": "ok", "code": "000.0", "data": {"exist": true}}
                """);

        assertTrue(service.isRegistered(7L));
    }

    @Test
    @DisplayName("미등록 회원이면 false를 돌려준다")
    void notRegistered() {
        respond(HttpMethod.GET, "/api/passwordless/status?userId=preen_7", """
                {"result": true, "msg": "ok", "code": "000.0", "data": {"exist": false}}
                """);

        assertFalse(service.isRegistered(7L));
    }

    @Test
    @DisplayName("등록하면 QR 정보를 돌려준다")
    void register() {
        respond(HttpMethod.POST, "/api/passwordless/register?userId=preen_7", """
                {"result": true, "msg": "ok", "code": "000.0", "data": {
                  "qr": "data:image/png;base64,AAA", "corpId": "corp", "registerKey": "key", "terms": 180,
                  "serverUrl": "https://auth.test", "pushConnectorUrl": "https://push.test",
                  "pushConnectorToken": "push-token", "userId": "preen_7"}}
                """);

        PasswordlessRegisterResponse response = service.register(7L);

        assertEquals("data:image/png;base64,AAA", response.qr());
        assertEquals("key", response.registerKey());
        assertEquals(180, response.terms());
    }

    @Test
    @DisplayName("로그인 요청 시 회원 ID와 IP를 보내고 세션 ID·서비스 비밀번호를 받는다")
    void requestLogin() {
        respond(HttpMethod.POST, "/api/passwordless/login-trigger?userId=preen_7&ip=10.0.0.1", """
                {"result": true, "msg": "ok", "code": "000.0", "data": {
                  "term": 60, "servicePassword": "123456", "userId": "preen_7", "sessionId": "1737360000000_abc"}}
                """);

        LoginTicket ticket = service.requestLogin(7L, "10.0.0.1");

        assertEquals("1737360000000_abc", ticket.sessionId());
        assertEquals("123456", ticket.servicePassword());
        assertEquals(60, ticket.term());
    }

    @Test
    @DisplayName("auth가 Y이면 승인이다")
    void approvedOnlyWhenAuthIsY() {
        respond(HttpMethod.GET, "/api/passwordless/result?userId=preen_7&sessionId=s1", """
                {"result": true, "msg": "ok", "code": "000.0", "data": {"auth": "Y", "userId": "preen_7", "hash": "h"}}
                """);

        assertEquals(PasswordlessLoginStatus.APPROVED, service.getLoginStatus(7L, "s1"));
    }

    @Test
    @DisplayName("auth가 W이면 hash가 있어도 대기다")
    void pendingEvenWithHash() {
        respond(HttpMethod.GET, "/api/passwordless/result?userId=preen_7&sessionId=s1", """
                {"result": true, "msg": "OK.", "code": "000.0", "data": {"auth": "W", "userId": "preen_7", "hash": "c0e0"}}
                """);

        assertEquals(PasswordlessLoginStatus.PENDING, service.getLoginStatus(7L, "s1"));
    }

    @Test
    @DisplayName("auth가 C이면 취소다")
    void cancelled() {
        respond(HttpMethod.GET, "/api/passwordless/result?userId=preen_7&sessionId=s1", """
                {"result": true, "msg": "ok", "code": "000.0", "data": {"auth": "C", "userId": "preen_7"}}
                """);

        assertEquals(PasswordlessLoginStatus.CANCELLED, service.getLoginStatus(7L, "s1"));
    }

    @Test
    @DisplayName("result false + code 000.1이면 시간초과다")
    void expired() {
        respond(HttpMethod.GET, "/api/passwordless/result?userId=preen_7&sessionId=s1", """
                {"result": false, "msg": "unknown server error.:no transaction error", "code": "000.1", "data": null}
                """);

        assertEquals(PasswordlessLoginStatus.EXPIRED, service.getLoginStatus(7L, "s1"));
    }

    @Test
    @DisplayName("인증 서버가 거절하면 PASSWORDLESS_REQUEST_FAILED를 던진다")
    void rejected() {
        respond(HttpMethod.POST, "/api/passwordless/withdrawal?userId=preen_7", """
                {"result": false, "msg": "not registered", "code": "100.1", "data": null}
                """);

        BusinessException error = assertThrows(BusinessException.class, () -> service.withdraw(7L));
        assertEquals(AuthErrorCode.PASSWORDLESS_REQUEST_FAILED, error.getErrorCode());
    }

    @Test
    @DisplayName("인증 서버 오류면 PASSWORDLESS_UNAVAILABLE을 던진다")
    void serverError() {
        server.expect(requestTo(BASE_URL + "/api/passwordless/cancel?userId=preen_7&sessionId=s1"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withServerError());

        BusinessException error = assertThrows(BusinessException.class, () -> service.cancel(7L, "s1"));
        assertEquals(AuthErrorCode.PASSWORDLESS_UNAVAILABLE, error.getErrorCode());
    }
}
