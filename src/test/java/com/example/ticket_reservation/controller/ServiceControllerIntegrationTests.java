package com.example.ticket_reservation.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.example.ticket_reservation.dto.AuthResponse;
import com.example.ticket_reservation.dto.EventRequest;
import com.example.ticket_reservation.dto.ReservationRequest;
import com.example.ticket_reservation.model.AppUser;
import com.example.ticket_reservation.model.Event;
import com.example.ticket_reservation.model.Reservation;
import com.example.ticket_reservation.model.Role;
import com.example.ticket_reservation.repository.EventRepository;
import com.example.ticket_reservation.repository.ReservationRepository;
import com.example.ticket_reservation.repository.UserRepository;

import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
        "app.jwt.secret=test-only-secret-key-for-ticket-reservation-tests-48-bytes",
        "app.jwt.expiration-ms=3600000"
})
@AutoConfigureMockMvc
class ServiceControllerIntegrationTests {

    private static final String PASSWORD = "Pass1234!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    private final List<String> userIds = new ArrayList<>();
    private final List<String> eventIds = new ArrayList<>();

    @AfterEach
    void cleanUpFixtures() {
        for (String eventId : eventIds) {
            reservationRepository.findByEventId(eventId).forEach(reservationRepository::delete);
            eventRepository.deleteById(eventId);
        }
        for (String userId : userIds) {
            userRepository.deleteById(userId);
        }
    }

    @Test
    void customerCanBookAndCancelSeatsOnlyOnce() throws Exception {
        AppUser customer = createUser(Role.CUSTOMER);
        Event event = createEvent("Test Concert", 5, customer.getId());
        String customerToken = login(customer.getUsername());

        MvcResult reservationResult = mockMvc.perform(post("/api/reservations")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ReservationRequest(event.getId(), 2))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationCode").isString())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andReturn();

        Reservation reservation = objectMapper.readValue(
                reservationResult.getResponse().getContentAsString(),
                Reservation.class);
        assertNotNull(reservation.getId());
        Reservation storedReservation = reservationRepository.findById(reservation.getId())
                .orElseThrow();
        assertNotNull(storedReservation.getCreatedAt());

        mockMvc.perform(get("/api/events/{id}", event.getId())
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(3));

        mockMvc.perform(get("/api/reservations/my")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventId").value(event.getId()));

        mockMvc.perform(delete("/api/reservations/{id}", reservation.getId())
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/events/{id}", event.getId())
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(5));

        mockMvc.perform(delete("/api/reservations/{id}", reservation.getId())
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isConflict());
    }

    @Test
    void bookingCannotExceedAvailableSeatsAndBookedEventsCannotBeDeleted() throws Exception {
        AppUser customer = createUser(Role.CUSTOMER);
        AppUser admin = createUser(Role.ADMIN);
        Event event = createEvent("Limited Seats", 5, customer.getId());
        String customerToken = login(customer.getUsername());
        String adminToken = login(admin.getUsername());

        mockMvc.perform(post("/api/reservations")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ReservationRequest(event.getId(), 6))))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/events/{id}", event.getId())
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(5));

        mockMvc.perform(post("/api/reservations")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ReservationRequest(event.getId(), 1))))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/events/{id}", event.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
    }

    @Test
    void simultaneousBookingsCannotOversellEventSeats() throws Exception {
        Event event = createEvent("Concurrent Bookings", 5, "test-organizer");
        List<String> customerTokens = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            customerTokens.add(login(createUser(Role.CUSTOMER).getUsername()));
        }

        ExecutorService executor = Executors.newFixedThreadPool(customerTokens.size());
        CountDownLatch ready = new CountDownLatch(customerTokens.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> responses = new ArrayList<>();
        try {
            for (String token : customerTokens) {
                responses.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to start booking requests");
                    }
                    return mockMvc.perform(post("/api/reservations")
                                    .header("Authorization", "Bearer " + token)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(json(new ReservationRequest(event.getId(), 2))))
                            .andReturn()
                            .getResponse()
                            .getStatus();
                }));
            }

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            long created = 0;
            long conflicts = 0;
            for (Future<Integer> response : responses) {
                int statusCode = response.get(20, TimeUnit.SECONDS);
                if (statusCode == 201) {
                    created++;
                } else if (statusCode == 409) {
                    conflicts++;
                }
            }

            assertEquals(2, created);
            assertEquals(8, conflicts);
            assertEquals(1, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());
            assertEquals(2, reservationRepository.findByEventId(event.getId()).size());
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void organizerCanEditOwnEventButCannotEditAnotherOrganizersEvent() throws Exception {
        AppUser organizer = createUser(Role.ORGANIZER);
        AppUser otherOrganizer = createUser(Role.ORGANIZER);
        Event ownEvent = createEvent("Own Event", 8, organizer.getId());
        Event otherEvent = createEvent("Other Event", 8, otherOrganizer.getId());
        String organizerToken = login(organizer.getUsername());
        EventRequest update = new EventRequest(
                "Updated Event",
                "Updated description",
                "Colombo",
                LocalDateTime.now().plusDays(30),
                10,
                new BigDecimal("1250.00"));

        mockMvc.perform(put("/api/events/{id}", ownEvent.getId())
                        .header("Authorization", "Bearer " + organizerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Event"))
                .andExpect(jsonPath("$.availableSeats").value(10));

        mockMvc.perform(put("/api/events/{id}", otherEvent.getId())
                        .header("Authorization", "Bearer " + organizerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(update)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", "Bearer " + organizerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanReadStatisticsAndCustomerCannot() throws Exception {
        AppUser admin = createUser(Role.ADMIN);
        AppUser customer = createUser(Role.CUSTOMER);
        String adminToken = login(admin.getUsername());
        String customerToken = login(customer.getUsername());

        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").isNumber())
                .andExpect(jsonPath("$.totalEvents").isNumber())
                .andExpect(jsonPath("$.ticketsSold").isNumber())
                .andExpect(jsonPath("$.totalRevenue").isNumber());

        MvcResult usersResult = mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertFalse(usersResult.getResponse().getContentAsString().contains("\"password\""));

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());
    }

    private AppUser createUser(Role role) {
        String username = "service-test-" + UUID.randomUUID();
        AppUser user = userRepository.save(new AppUser(
                username,
                passwordEncoder.encode(PASSWORD),
                "Service Test",
                role));
        userIds.add(user.getId());
        return user;
    }

    private Event createEvent(String name, int seats, String organizerId) {
        Event event = eventRepository.save(new Event(
                name,
                "Integration test event",
                "Colombo",
                LocalDateTime.now().plusDays(45),
                seats,
                new BigDecimal("1000.00"),
                organizerId));
        eventIds.add(event.getId());
        return event;
    }

    private String login(String username) throws Exception {
        String body = """
                {
                  "username": "%s",
                  "password": "%s"
                }
                """.formatted(username, PASSWORD);
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readValue(response, AuthResponse.class).token();
    }

    private String json(Object value) {
        return objectMapper.writeValueAsString(value);
    }
}
