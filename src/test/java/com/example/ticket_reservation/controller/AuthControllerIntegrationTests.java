package com.example.ticket_reservation.controller;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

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
import com.example.ticket_reservation.model.AppUser;
import com.example.ticket_reservation.repository.UserRepository;

import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
        "app.jwt.secret=test-only-secret-key-for-ticket-reservation-tests-48-bytes",
        "app.jwt.expiration-ms=3600000"
})
@AutoConfigureMockMvc
class AuthControllerIntegrationTests {

    private static final String PASSWORD = "Pass1234!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    private final String username = "auth-test-" + UUID.randomUUID();

    @AfterEach
    void removeTestUser() {
        userRepository.findByUsername(username).ifPresent(userRepository::delete);
    }

    @Test
    void customerCanRegisterLoginAndAccessCurrentUserEndpoint() throws Exception {
        String registerBody = """
                {
                  "username": "%s",
                  "password": "%s",
                  "fullName": "Auth Test",
                  "role": "CUSTOMER"
                }
                """.formatted(username, PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.password").doesNotExist());

        AppUser storedUser = userRepository.findByUsername(username).orElseThrow();
        assertNotEquals(PASSWORD, storedUser.getPassword());
        assertTrue(passwordEncoder.matches(PASSWORD, storedUser.getPassword()));

        String loginBody = """
                {
                  "username": "%s",
                  "password": "%s"
                }
                """.formatted(username, PASSWORD);
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andReturn();

        AuthResponse authResponse = objectMapper.readValue(
                loginResult.getResponse().getContentAsString(),
                AuthResponse.class);

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + authResponse.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void registrationCannotCreateAnOrganizerAndProtectedEndpointRejectsMissingToken()
            throws Exception {
        String registerBody = """
                {
                  "username": "%s",
                  "password": "%s",
                  "fullName": "Auth Test",
                  "role": "ORGANIZER"
                }
                """.formatted(username, PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }
}
