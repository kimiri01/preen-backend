package com.preen.preen_backend.payment.client;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.payment.config.TossPaymentProperties;
import com.preen.preen_backend.payment.dto.PaymentDtos.ConfirmRequest;
import com.preen.preen_backend.payment.exception.PaymentErrorCode;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.OffsetDateTime;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@EnableConfigurationProperties(TossPaymentProperties.class)
public class TossPaymentClient {
    private final RestClient restClient;
    private final TossPaymentProperties properties;

    public TossPaymentClient(TossPaymentProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(8));
        this.restClient = RestClient.builder().baseUrl("https://api.tosspayments.com")
                .requestFactory(requestFactory)
                .build();
        this.properties = properties;
    }

    public Approval confirm(ConfirmRequest request) {
        String secretKey = testSecretKey();
        Approval approval;
        try {
            approval = restClient.post()
                    .uri("/v1/payments/confirm")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBasicAuth(secretKey, ""))
                    .header("Idempotency-Key", request.orderId())
                    .body(request)
                    .retrieve()
                    .body(Approval.class);
            return requireCompletedPayment(request, approval);
        } catch (RestClientException | BusinessException error) {
            return lookupCompletedPayment(request);
        }
    }

    // 승인 응답이 불확실할 때 토스에 기존 거래의 상태를 조회합니다.
    public Approval lookupCompletedPayment(ConfirmRequest request) {
        String secretKey = testSecretKey();
        Approval approval;
        try {
            approval = restClient.get()
                    .uri("/v1/payments/{paymentKey}", request.paymentKey())
                    .headers(headers -> headers.setBasicAuth(secretKey, ""))
                    .retrieve()
                    .body(Approval.class);
        } catch (RestClientException error) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE);
        }
        return requireCompletedPayment(request, approval);
    }

    //결제의 현재 상태(DONE, CANCELED, ABORTED 등)를 조회합니다. 주문, 결제 키, 금액이 맞을 때만 그대로 돌려줍니다.
    public Approval lookupPayment(ConfirmRequest request){
        String secretKey = testSecretKey();
        Approval approval;
        try {
            approval = restClient.get()
                    .uri("/v1/payments/{paymentKey}", request.paymentKey())
                    .headers(headers -> headers.setBasicAuth(secretKey, ""))
                    .retrieve()
                    .body(Approval.class);
        } catch (RestClientException error){
                throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE);
        }
        return validateApproval(request, approval);
    }

    // 결제를 cancelAmount만큼 취소합니다. 같은 idempotencyKey로 다시 부르면 토스가 처음 결과를 돌려줍니다.
    public void cancel(String paymentKey, BigDecimal cancelAmount, String cancelReason, String idempotencyKey) {
        String secretKey = testSecretKey();
        CancelResult result;
        try {
            result = restClient.post()
                    .uri("/v1/payments/{paymentKey}/cancel", paymentKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBasicAuth(secretKey, ""))
                    .header("Idempotency-Key", idempotencyKey)
                    .body(new CancelBody(cancelReason, cancelAmount.longValueExact()))
                    .retrieve()
                    .body(CancelResult.class);
        } catch (RestClientException error) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_CANCEL_FAILED);
        }
        boolean cancelled = result != null
                && ("CANCELED".equals(result.status()) || "PARTIAL_CANCELED".equals(result.status()));
        if (!cancelled) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_CANCEL_FAILED);
        }
    }

    private String testSecretKey() {
        String secretKey = properties.secretKey();
        // 현재 연동 검증에는 주문서형 테스트 키를 사용한다.
        if (secretKey == null || !secretKey.startsWith("test_gsk") || secretKey.length() <= 8) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_TEST_KEY_REQUIRED);
        }

        return secretKey;
    }

    private Approval requireCompletedPayment(ConfirmRequest request, Approval approval) {
        Approval verified = validateApproval(request, approval);
        if ("ABORTED".equals(verified.status()) || "EXPIRED".equals(verified.status())) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_REJECTED);
        }
        if (!"DONE".equals(verified.status()) || verified.approvedAt() == null) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE);
        }
        return verified;
    }

    private Approval validateApproval(ConfirmRequest request, Approval approval) {
        if (approval == null
                || !request.orderId().equals(approval.orderId())
                || !request.paymentKey().equals(approval.paymentKey())
                || approval.totalAmount() == null
                || approval.totalAmount().compareTo(request.amount()) != 0
                || approval.status() == null) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE);
        }
        return approval;
    }

    public record Approval(
            String orderId,
            String paymentKey,
            BigDecimal totalAmount,
            String status,
            OffsetDateTime approvedAt
    ) {}

    private record CancelBody(String cancelReason, long cancelAmount) {}

    private record CancelResult(String paymentKey, String status) {}
}
