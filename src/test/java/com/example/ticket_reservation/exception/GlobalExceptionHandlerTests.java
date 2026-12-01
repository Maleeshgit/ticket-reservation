package com.example.ticket_reservation.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.http.ResponseEntity;

import com.example.ticket_reservation.dto.ErrorResponse;

class GlobalExceptionHandlerTests {

    @Test
    void apiExceptionUsesItsHttpStatusAndIncludesRequestPath() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/events/event-1");

        ResponseEntity<ErrorResponse> response = handler.handleApiException(
                new ApiException(HttpStatus.NOT_FOUND, "Event not found"),
                request);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals("/api/events/event-1", response.getBody().path());
        assertEquals("Event not found", response.getBody().message());
    }
}
