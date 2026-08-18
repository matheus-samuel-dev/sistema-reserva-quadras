package com.playspace.api.reservation;

import com.playspace.api.payment.PaymentMethod;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;

/** Stable HTTP projection that never exposes credentials or Hibernate internals. */
public record ReservationResponse(
        Long id,
        String code,
        ClientSummary client,
        CourtSummary court,
        String modality,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        int players,
        BigDecimal totalValue,
        ReservationStatus status,
        PaymentMethod paymentMethod,
        String notes,
        String history,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static ReservationResponse from(Reservation reservation) {
        return new ReservationResponse(
                reservation.getId(),
                reservation.getCode(),
                new ClientSummary(reservation.getClient().getId(), reservation.getClient().getName()),
                new CourtSummary(
                        reservation.getCourt().getId(),
                        reservation.getCourt().getName(),
                        reservation.getCourt().getModality()
                ),
                reservation.getModality(),
                reservation.getDate(),
                reservation.getStartTime(),
                reservation.getEndTime(),
                reservation.getPlayers(),
                reservation.getTotalValue(),
                reservation.getStatus(),
                reservation.getPaymentMethod(),
                reservation.getNotes(),
                reservation.getHistory(),
                reservation.getCreatedAt(),
                reservation.getUpdatedAt()
        );
    }

    public record ClientSummary(Long id, String name) {}

    public record CourtSummary(Long id, String name, String modality) {}
}
