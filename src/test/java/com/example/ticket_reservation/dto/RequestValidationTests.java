package com.example.ticket_reservation.dto;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class RequestValidationTests {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidatorFactory() {
        validatorFactory.close();
    }

    @Test
    void reservationRequestAllowsOneToTenSeatsOnly() {
        Set<ConstraintViolation<ReservationRequest>> tooFewSeats =
                validator.validate(new ReservationRequest("event-1", 0));
        Set<ConstraintViolation<ReservationRequest>> tooManySeats =
                validator.validate(new ReservationRequest("event-1", 11));
        Set<ConstraintViolation<ReservationRequest>> validSeats =
                validator.validate(new ReservationRequest("event-1", 2));

        assertTrue(tooFewSeats.stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("seats")));
        assertTrue(tooManySeats.stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("seats")));
        assertTrue(validSeats.isEmpty());
    }

    @Test
    void eventRequestRejectsDatesThatAreNotInTheFuture() {
        EventRequest request = new EventRequest(
                "Concert",
                "Lab event",
                "Colombo",
                LocalDateTime.now().minusMinutes(1),
                20,
                new BigDecimal("1000.00"));

        assertTrue(validator.validate(request).stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("eventDate")));
    }
}
