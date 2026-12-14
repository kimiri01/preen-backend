package com.preen.preen_backend.payment.service;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.payment.client.TossPaymentClient;
import com.preen.preen_backend.payment.client.TossPaymentClient.Approval;
import com.preen.preen_backend.payment.dto.PaymentDtos.ConfirmRequest;
import com.preen.preen_backend.payment.dto.PaymentDtos.PrepareResponse;
import com.preen.preen_backend.payment.dto.PaymentDtos.ConfirmResponse;
import com.preen.preen_backend.payment.entity.Payment;
import com.preen.preen_backend.payment.entity.Payment.Status;
import com.preen.preen_backend.payment.entity.PaymentLog.EventType;
import com.preen.preen_backend.payment.exception.PaymentErrorCode;
import com.preen.preen_backend.payment.repository.PaymentRepository;
import com.preen.preen_backend.payment.repository.PaymentReservationRepository;
import com.preen.preen_backend.payment.repository.PaymentReservationRepository.PaymentReservation;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class PaymentCommandService {
    /** 날짜·시각은 서버 시간대와 상관없이 한국 시간으로 계산한다. */
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private static final String NOT_CONFIRMABLE_REASON = "예약 확정 불가로 결제 취소";

    private final PaymentReservationRepository reservations;
    private final PaymentRepository payments;
    private final TossPaymentClient tossPaymentClient;
    private final PaymentLogCommandService paymentLogs;
    private final PaymentRefundService paymentRefundService;
    private final TransactionTemplate transactionTemplate;

    @Transactional
    public PrepareResponse preparePayment(long userId, long reservationId) {
        PaymentReservation reservation = reservations.findOwnedReservationForUpdate(reservationId, userId)
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_RESERVATION_NOT_FOUND));
        validateReservationPayable(reservation);

        BigDecimal amount = reservation.totalPrice().stripTrailingZeros();
        boolean invalidAmount = amount.signum() <= 0 || amount.scale() > 0;
        if (invalidAmount) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_INVALID_AMOUNT);
        }

        //결과를 모르는 승인이 있으면 새 결제를 만들지 않는다. 두 번 결제되는 것을 막는다.
        if(payments.existsByReservationIdAndStatus(reservationId, Status.APPROVING)){
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE);
        }

        Payment payment = payments.findFirstByReservationIdAndStatusOrderByIdDesc(reservationId, Status.READY)
                .orElseGet(() -> payments.save(Payment.prepareTossPayment(
                        reservationId, "preen-" + UUID.randomUUID(), amount)));
        if (payment.getAmount().compareTo(amount) != 0) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_INVALID_AMOUNT);
        }
        return new PrepareResponse(payment.getOrderId(), payment.getAmount(), "PREEN 예약 " + reservation.reservationNo());
    }


    /**
     * 결제를 승인한다.
     * 1. APPROVING + paymentKey를 저장하고 커밋한다.
     * 2. 트랜잭션 밖에서 토스를 호출한다. 여기서 서버가 남아도 APPROVING이 남아 대사 스케줄러가 정리한다.
     * 3. 예약, 결제 행을 다시 잠그고 결과를 반영한다.
     */
    public ConfirmResponse confirmPayment(long userId, ConfirmRequest request){
        ApprovalStart start = transactionTemplate.execute(tx -> startApproval(userId, request));
        if (start.confirmed() != null) {
            return start.confirmed();
        }
        TossResult result = callToss(request, start.lookupOnly());
        Outcome outcome = transactionTemplate.execute(tx -> applyResult(request.orderId(), result, true));
        return outcome.responseOrThrow();
    }

    /** APPROVING으로 남은 결제 1건을 토스에 조회해 정리한다. 대사 스케줄러가 부른다.*/
    public void reconcileApproval(long paymentId){
        Payment payment = payments.findById(paymentId)
                .filter(row -> row.getStatus()==Status.APPROVING)
                .orElse(null);
        if(payment == null){
            return;
        }
        ConfirmRequest request = new ConfirmRequest(payment.getOrderId(), payment.getPaymentKey(), payment.getAmount());
        TossResult result = callToss(request, true);
        if(result.kind() == ResultKind.UNKNOWN){
            return; // 다음 주기에 다시 확인
        }
        transactionTemplate.execute(tx -> applyResult(payment.getOrderId(), result, false));
    }

    //1단계: 검사를 마친 뒤 APPROVING으로 바꾼다. 이 트랜잭션이 커밋된 뒤에 토스를 부른다.
    private ApprovalStart startApproval(long userId, ConfirmRequest request) {
        long reservationId = payments.findReservationIdByOrderId(request.orderId())
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND));
        PaymentReservation reservation = reservations.findOwnedReservationForUpdate(reservationId, userId)
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND));

        // 만료 처리와 같은 예약 행을 먼저 잠그고, 잠금 이후의 결제 상태를 읽는다.
        Payment payment = payments.findByOrderIdForUpdate(request.orderId())
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND));

        boolean amountMismatch = payment.getAmount().compareTo(request.amount()) != 0
                || reservation.totalPrice().compareTo(payment.getAmount()) != 0;
        if (amountMismatch) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_INVALID_AMOUNT);
        }

        if (payment.getStatus() == Status.PAID) {
            if (!request.paymentKey().equals(payment.getPaymentKey())) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_CONFIRM_MISMATCH);
            }
            if (!"CONFIRMED".equals(reservation.status())) {
                throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_READY);
            }
            return ApprovalStart.alreadyConfirmed(confirmedResponse(payment));
        }

        String attemptedKey = payment.getPaymentKey();
        boolean retry = attemptedKey != null;
        if( retry && ! attemptedKey.equals(request.paymentKey())){
            throw new BusinessException(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE);
        }

        //앞선 승인의 결과를 모른다. 결제 제한 시간이 지났어도 토스 조회로 결과를 확인한다.
        if(payment.getStatus() == Status.APPROVING){
            return ApprovalStart.callToss(true);
        }

        validateReservationPayable(reservation);
        boolean readyTossPayment = payment.getStatus() == Status.READY
                && "TOSS_PAYMENTS".equals(payment.getPgProvider());
        if (!readyTossPayment) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_READY);
        }
        List<Long> inventoryIds = reservations.findHeldInventoryIds(reservationId);
        boolean holdCoversStay = reservation.nights() > 0 && inventoryIds.size() == reservation.nights();
        if (!holdCoversStay) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_HOLD_UNAVAILABLE);
        }

        payment.startApproval(request.paymentKey());
        return ApprovalStart.callToss(retry);
    }

    // 2단계 : 트랜잭션 밖에서 토스를 부른다. 예외 대신 결과 종류로 돌려준다.
    private TossResult callToss(ConfirmRequest request, boolean lookupOnly){
        try{
            Approval approval = lookupOnly
                    ? tossPaymentClient.lookupPayment(request)
                    : tossPaymentClient.confirm(request);
            return TossResult.of(approval);
        } catch (BusinessException error) {
            boolean rejected = error.getErrorCode() == PaymentErrorCode.PAYMENT_TOSS_REJECTED;
            return new TossResult(rejected ? ResultKind.REJECTED : ResultKind.UNKNOWN, null);
        }
    }

    //3단계: 예약, 결제 행을 다시 잠그고 토스 결과를 반영한다. 고객 승인과 대사 스케줄러가 같이 쓴다.
    private Outcome applyResult(String orderId, TossResult result, boolean byCustomer){
        long reservationId = payments.findReservationIdByOrderId(orderId)
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND));
        long userId = reservations.findUserId(reservationId)
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_RESERVATION_NOT_FOUND));
        PaymentReservation reservation = reservations.findOwnedReservationForUpdate(reservationId, userId)
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_RESERVATION_NOT_FOUND));
        Payment payment = payments.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new BusinessException(PaymentErrorCode.PAYMENT_ORDER_NOT_FOUND));

        //그 사이 대사 스케줄러나 다른 요청이 먼저 정리했다.
        if(payment.getStatus() != Status.APPROVING){
            boolean confirmed = payment.getStatus() == Status.PAID && "CONFIRMED".equals(reservation.status());
            return confirmed
                    ? Outcome.confirmed(confirmedResponse(payment))
                    : Outcome.failed(PaymentErrorCode.PAYMENT_ORDER_NOT_READY);
        }
        return switch (result.kind()){
            case DONE -> applyDone(payment, reservation, reservationId, userId, result.approval());
            case CANCELED -> {
                payment.markPaid(payment.getPaymentKey(), toKst(result.approval().approvedAt()));
                paymentRefundService.recordCanceledInFull(payment, NOT_CONFIRMABLE_REASON);
                yield Outcome.failed(PaymentErrorCode.PAYMENT_ORDER_NOT_READY);
            }
            case REJECTED -> {
                payment.markFailed();
                paymentLogs.record(payment.getId(), EventType.CONFIRM_REJECTED, PaymentErrorCode.PAYMENT_TOSS_REJECTED.name());
                yield Outcome.failed(PaymentErrorCode.PAYMENT_TOSS_REJECTED);
            }
            case UNKNOWN -> {
                if(byCustomer){
                    paymentLogs.record(payment.getId(), EventType.CONFIRM_UNKNOWN, PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE.name());
                }
                yield Outcome.failed(PaymentErrorCode.PAYMENT_TOSS_RESULT_UNAVAILABLE);
            }
        };
    }




    private ConfirmResponse confirmedResponse(Payment payment) {
        OffsetDateTime approvedAt = payment.getPaidAt().atZone(KST).toOffsetDateTime();
        return new ConfirmResponse(payment.getReservationId(), payment.getOrderId(),
                payment.getAmount(), "CONFIRMED", approvedAt);
    }

    private void validateReservationPayable(PaymentReservation reservation) {
        if (!reservation.holdExpiresAt().isAfter(LocalDateTime.now(KST))) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_RESERVATION_EXPIRED);
        }
        if (!"PENDING".equals(reservation.status())) {
            throw new BusinessException(PaymentErrorCode.PAYMENT_RESERVATION_NOT_PENDING);
        }
    }


    // 토스에서 승인됐다. 예약이 아직 PENDING이고 객실을 잡고 있으면 확정하고, 아니면 전액 취소한다.
    private Outcome applyDone(Payment payment, PaymentReservation reservation, long reservationId, long userId, Approval approval){
        paymentLogs.record(payment.getId(), EventType.CONFIRM_DONE, null);
        payment.markPaid(approval.paymentKey(), toKst(approval.approvedAt()));

        List<Long> inventoryIds = reservations.findHeldInventoryIds(reservationId);
        boolean confirmable = "PENDING".equals(reservation.status())
                && reservation.nights() > 0
                && inventoryIds.size() == reservation.nights();
        if(!confirmable) {
            paymentRefundService.refundInFull(payment, NOT_CONFIRMABLE_REASON);
            return Outcome.failed(PaymentErrorCode.PAYMENT_HOLD_UNAVAILABLE);
        }
        reservations.confirmReservation(reservationId, userId, inventoryIds);
        return Outcome.confirmed(confirmedResponse(payment));
    }


    private static LocalDateTime toKst(OffsetDateTime approvedAt){
        return approvedAt == null
                ? LocalDateTime.now(KST)
                : approvedAt.atZoneSameInstant(KST).toLocalDateTime();
    }

    /** 1단계 결과. 이미 확정된 주문이면 confirmed, 아니면 토스 승인할지(false), 조회할지(true).*/
    private record ApprovalStart(ConfirmResponse confirmed, boolean lookupOnly){
        static ApprovalStart alreadyConfirmed(ConfirmResponse response){
            return new ApprovalStart(response, false);
        }
        static ApprovalStart callToss(boolean lookupOnly){
            return new ApprovalStart(null, lookupOnly);
        }
    }

    private enum ResultKind { DONE, CANCELED, REJECTED, UNKNOWN}

    /** 토스 승인, 조회 결과를 네 가지로 나눈다*/
    private record TossResult(ResultKind kind, Approval approval){
        static TossResult of(Approval approval){
            ResultKind kind = switch (approval.status()){
                case "DONE" -> approval.approvedAt() != null ? ResultKind.DONE : ResultKind.UNKNOWN;
                case "CANCELED" -> ResultKind.CANCELED;
                case "ABORTED", "EXPIRED" -> ResultKind.REJECTED;
                default -> ResultKind.UNKNOWN; //IN_PROGRESS, PARTIAL_CANCELED 등
            };
            return new TossResult(kind, approval);
        }
    }

    /** 3단계 결과. 트랜잭션을 커밋한 뒤에 예외를 던지기 위해 결과로 돌려준다.*/
    private record Outcome(ConfirmResponse response, PaymentErrorCode error){
        static Outcome confirmed(ConfirmResponse response){
            return new Outcome(response, null);
        }
        static Outcome failed(PaymentErrorCode error){
            return new Outcome(null, error);
        }
        ConfirmResponse responseOrThrow(){
            if(error!=null){
                throw new BusinessException(error);
            }
            return response;
        }
    }


     }
