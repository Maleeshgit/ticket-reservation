package com.example.ticket_reservation.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.example.ticket_reservation.model.Reservation;
import com.example.ticket_reservation.model.ReservationStatus;

public interface ReservationRepository extends MongoRepository<Reservation, String> {

    List<Reservation> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    List<Reservation> findByEventId(String eventId);

    List<Reservation> findByEventIdIn(Collection<String> eventIds);

    List<Reservation> findByStatus(ReservationStatus status);

    boolean existsByEventId(String eventId);

    boolean existsByEventIdAndStatus(String eventId, ReservationStatus status);
}
