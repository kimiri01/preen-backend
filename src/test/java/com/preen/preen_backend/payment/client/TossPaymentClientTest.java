package com.preen.preen_backend.payment.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.payment.config.TossPaymentProperties;
import com.preen.preen_backend.payment.dto.PaymentDtos.ConfirmRequest;
import com.preen.preen_backend.payment.exception.PaymentErrorCode;
import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TossPaymentClientTest {
    private static final String BASE_URL = "https://api.tosspayments.com";
    private static final ConfirmRequest REQUEST =
            new ConfirmRequest("order-123", "payment-key", new BigDecimal("120000"));

    private TossPaymentClient client;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new TossPaymentClient(new TossPaymentProperties("test_gsk_example"));
        ReflectionTestUtils.setField(client, "restClient", builder.build());
    }

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {"BAD_REQUEST", "BAD_GATEWAY"})
    void approvalErrorFallsBackToLookup(HttpStatus approvalStatus) {
        expectApprovalError(approvalStatus);
        expectLookup("DONE", 120000);

        assertEquals("DONE", client.confirm(REQUEST).status());
    }

    @Test
    void terminalLookupResultIsReturnedAsRejection() {
        expectApprovalError(HttpStatus.FORBIDDEN);
        expectLookup("ABORTED", 120000);

        BusinessException error = assertThrows(BusinessException.class, () -> client.confirm(REQUEST));
        assertEquals(PaymentErrorCode.PAYMENT_TOSS_REJECTED, error.getErrorCode());
        assertEquals(HttpStatus.PAYMENT_REQUIRED, error.getErrorCode().status());
    }

    @Test
    void failedLookupLeavesApprovalOutcomeUnknown() {
        expectApprovalError(HttpStatus.BAD_GATEWAY);
        server.expect(requestTo(BASE_URL + "/v1/payments/payment-key"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertUnavailable();
    }

    @Test
    void lookupWithMismatchedAmountCannotConfirmThePayment() {
        expectApprovalError(HttpStatus.BAD_REQUEST);
        expectLookup("DONE", 1000);

        assertUnavailable();
    }

    @Test
    void lookupPaymentReturnsAnyStatusOfTheSameOrder() {
        expectLookup("CANCELED", 120000);

        assertEquals("CANCELED", client.lookupPayment(REQUEST).status());
    }

    @Test
    void lookupPaymentWithMismatchedAmountIsUnavailable() {
        expectLookup("DONE", 1000);

        BusinessException error = assertThrows(BusinessException.class, () -> client.lookupPayment(REQUEST));
        assertEquals(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE, error.getErrorCode());
    }

    private void assertUnavailable() {
        BusinessException error = assertThrows(BusinessException.class, () -> client.confirm(REQUEST));
        assertEquals(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE, error.getErrorCode());
        assertEquals(HttpStatus.BAD_GATEWAY, error.getErrorCode().status());
    }

    private void expectApprovalError(HttpStatus status) {
        server.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", REQUEST.orderId()))
                .andRespond(withStatus(status));
    }

    private void expectLookup(String status, int amount) {
        server.expect(requestTo(BASE_URL + "/v1/payments/payment-key"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"orderId":"order-123","paymentKey":"payment-key","totalAmount":%d,
                         "status":"%s","approvedAt":"2026-12-02T10:30:00+09:00"}
                        """.formatted(amount, status), MediaType.APPLICATION_JSON));
    }
}
