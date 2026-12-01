package com.example.ticket_reservation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record ReservationRequest(
        @NotBlank(message = "Event ID is required") String eventId,
        @Min(value = 1, message = "At least one seat must be reserved")
        @Max(value = 10, message = "No more than 10 seats can be reserved")
        int seats) {
}
