package com.leoneferito.payment;

import java.time.Instant;

public interface PaymentGateway {
   String name();
    String clientKey();
    boolean isReady();
    Payment approve(String key, String orderId, long amount);
    Payment fetch(String key);
    Payment cancel(String key, String orderId, String reason, String requestId, Long amount);

    /** 결제사가 "이미 쓴 취소 번호" 라고 거절했다 — 앞선 시도가 실패했는지 성공했는지는 이것만으로 알 수 없다. */
    String DUPLICATE_REQUEST = "DUPLICATE_REQUEST";

    /**
     * 환불 — 앞선 시도가 있었어도 막히지 않고, 두 번 나가지도 않게.
     *
     * <p>나이스페이는 거절한 취소의 번호도 다시 받지 않는다. 번호가 고정이면 한 번 실패한 환불은 영영 다시 할 수 없다(2026-12-22).
     * 그렇다고 매번 새 번호를 쓰면, 응답만 놓친 환불이 두 번 나갈 수 있다. 그래서 먼저 고정 번호로 보내고,
     * "이미 쓴 번호" 일 때만 결제사에 실제 환불액을 물어 정한다:
     * <ul>
     *   <li>아직 환불되지 않았다 → 새 번호로 다시 보낸다.</li>
     *   <li>이번 금액만큼 이미 환불됐다 → 다시 보내지 않는다. 부르는 쪽은 성공으로 기록하면 된다.</li>
     *   <li>그 밖의 금액이거나 확인할 수 없다 → 멈춘다. 사람이 본다.</li>
     * </ul>
     *
     * @param amount          이번에 돌려줄 금액. null 이면 남은 금액 전부
     * @param recordedRefunds 우리가 이 주문에 이미 기록한 환불 합계
     */
    default Payment refund(String key, String orderId, String reason, String requestId, Long amount, long recordedRefunds) {
        try {
            return cancel(key, orderId, reason, requestId, amount);
        } catch (PaymentException e) {
            if (!DUPLICATE_REQUEST.equals(e.getCode())) {
                throw e;
            }
        }
        Payment now = fetch(key);
        if (now.totalAmount() == null || now.balanceAmount() == null || now.status() == Status.OTHER) {
            throw new PaymentException("REFUND_UNKNOWN",
                    "결제사에서 환불 상태를 확인하지 못해 환불을 보내지 않았습니다. 잠시 후 다시 시도해 주세요.");
        }
        long unrecorded = now.refundedAmount() - recordedRefunds;
        if (unrecorded == 0) {
            return cancel(key, orderId, reason, requestId + "-" + Long.toString(System.currentTimeMillis(), 36), amount);
        }
        if (unrecorded == (amount == null ? now.totalAmount() - recordedRefunds : amount)) {
            return now;
        }
        throw new PaymentException("REFUND_MISMATCH", String.format(
                "결제사에는 이미 %,d원이 환불된 것으로 나옵니다(우리 기록 %,d원). 환불을 보내지 않았습니다. 결제사 관리자에서 확인해 주세요.",
                now.refundedAmount(), recordedRefunds));
    }

    enum Status {
        PAID,
        CANCELLED,
        PARTIAL_CANCELLED,
        OTHER
    }

    record Payment(String key, String orderId, Status status, String method, Long totalAmount, Long balanceAmount, Instant approvedAt) {
        public long refundedAmount() {
            return totalAmount == null || balanceAmount == null ? 0 : totalAmount - balanceAmount;
        }
    }
class PaymentException extends RuntimeException {
        private final String code;
        public PaymentException(String code, String message) {
            super(message);
            this.code = code;
        }
        public String getCode() {
            return code;
        }
    }
}