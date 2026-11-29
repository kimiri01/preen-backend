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
import org.springframework.web.client.RestClientResponseException;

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
        String secretKey = properties.secretKey();
        // 현재 연동 검증에는 주문서형 테스트 키를 사용한다.
        if (secretKey == null || !secretKey.startsWith("test_gsk") || secretKey.length() <= 8) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_TEST_KEY_REQUIRED);
        }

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
        } catch (RestClientResponseException error) {
            if (error.getStatusCode().is4xxClientError()) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_REJECTED);
            }
            return lookupCompletedPayment(request, secretKey);
        } catch (RestClientException error) {
            return lookupCompletedPayment(request, secretKey);
        }

        return validateApproval(request, approval);
    }

    private Approval lookupCompletedPayment(ConfirmRequest request, String secretKey) {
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
        Approval confirmed = validateApproval(request, approval);
        if (!"DONE".equals(confirmed.status()) || confirmed.approvedAt() == null) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE);
        }
        return confirmed;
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
}
