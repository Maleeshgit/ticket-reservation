package com.example.ticket_reservation.service;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;

import com.example.ticket_reservation.dto.StatsResponse;
import com.example.ticket_reservation.dto.UserResponse;
import com.example.ticket_reservation.model.ReservationStatus;
import com.example.ticket_reservation.repository.EventRepository;
import com.example.ticket_reservation.repository.ReservationRepository;
import com.example.ticket_reservation.repository.UserRepository;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final ReservationRepository reservationRepository;

    public AdminService(
            UserRepository userRepository,
            EventRepository eventRepository,
            ReservationRepository reservationRepository) {
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.reservationRepository = reservationRepository;
    }

    public List<UserResponse> getUsers() {
        return userRepository.findAll().stream()
                .map(user -> new UserResponse(
                        user.getId(),
                        user.getUsername(),
                        user.getFullName(),
                        user.getRole()))
                .toList();
    }

    public StatsResponse getStats() {
        var confirmedReservations = reservationRepository.findByStatus(ReservationStatus.CONFIRMED);
        long ticketsSold = confirmedReservations.stream()
                .mapToLong(reservation -> reservation.getSeats())
                .sum();
        BigDecimal revenue = confirmedReservations.stream()
                .map(reservation -> reservation.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new StatsResponse(
                userRepository.count(),
                eventRepository.count(),
                ticketsSold,
                revenue);
    }
}
