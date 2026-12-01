package com.example.ticket_reservation.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.example.ticket_reservation.model.ReservationStatus;

public record ReservationResponse(
        String id,
        String reservationCode,
        String customerId,
        String eventId,
        int seats,
        BigDecimal amount,
        ReservationStatus status,
        Instant createdAt) {
}
