package com.example.ticket_reservation.repository;

import java.util.List;
import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import com.example.ticket_reservation.model.Event;

public interface EventRepository extends MongoRepository<Event, String> {

    Page<Event> findByNameContainingIgnoreCase(String name, Pageable pageable);

    List<Event> findByOrganizerId(String organizerId);

    boolean existsByNameAndEventDate(String name, LocalDateTime eventDate);
}
