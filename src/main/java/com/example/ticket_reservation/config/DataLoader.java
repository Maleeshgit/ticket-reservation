package com.example.ticket_reservation.config;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.example.ticket_reservation.model.AppUser;
import com.example.ticket_reservation.model.Event;
import com.example.ticket_reservation.model.Role;
import com.example.ticket_reservation.repository.EventRepository;
import com.example.ticket_reservation.repository.UserRepository;

@Component
public class DataLoader implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(DataLoader.class);

    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final PasswordEncoder passwordEncoder;

    public DataLoader(
            UserRepository userRepository,
            EventRepository eventRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        AppUser admin = seedUser("admin", "admin123", "System Administrator", Role.ADMIN);
        AppUser organizer = seedUser("organizer", "organizer123", "Sample Organizer", Role.ORGANIZER);
        seedUser("customer", "customer123", "Sample Customer", Role.CUSTOMER);

        seedEvent(
                "Your Name Concert",
                "Lab 08 sample event",
                "Colombo",
                LocalDateTime.of(2030, 12, 31, 18, 0),
                20,
                new BigDecimal("1000.00"),
                organizer.getId());
        seedEvent(
                "Full-Stack Tech Summit",
                "A sample technology conference",
                "Kelaniya",
                LocalDateTime.of(2031, 6, 15, 10, 0),
                100,
                new BigDecimal("1500.00"),
                organizer.getId());

        logger.info("Sample data is ready (admin account ID: {})", admin.getId());
    }

    private AppUser seedUser(String username, String password, String fullName, Role role) {
        return userRepository.findByUsername(username).orElseGet(() -> {
            AppUser user = userRepository.save(new AppUser(
                    username,
                    passwordEncoder.encode(password),
                    fullName,
                    role));
            logger.info("Created sample {} account '{}'", role, username);
            return user;
        });
    }

    private void seedEvent(
            String name,
            String description,
            String venue,
            LocalDateTime eventDate,
            int totalSeats,
            BigDecimal ticketPrice,
            String organizerId) {
        if (eventRepository.existsByNameAndEventDate(name, eventDate)) {
            return;
        }

        eventRepository.save(new Event(
                name,
                description,
                venue,
                eventDate,
                totalSeats,
                ticketPrice,
                organizerId));
        logger.info("Created sample event '{}'", name);
    }
}
