package com.playspace.api.payment;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Stable payment projection with only the reservation fields consumed by clients. */
public record PaymentResponse(
        Long id,
        ReservationReference reservation,
        PaymentMethod method,
        PaymentStatus status,
        BigDecimal amount,
        String transactionCode,
        OffsetDateTime paidAt,
        OffsetDateTime refundedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                new ReservationReference(
                        payment.getReservation().getId(),
                        payment.getReservation().getCode()
                ),
                payment.getMethod(),
                payment.getStatus(),
                payment.getAmount(),
                payment.getTransactionCode(),
                payment.getPaidAt(),
                payment.getRefundedAt(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }

    public record ReservationReference(Long id, String code) {}
}
