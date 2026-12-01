package com.example.ticket_reservation.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import com.example.ticket_reservation.model.Event;

public interface EventRepository extends MongoRepository<Event, String> {

    Page<Event> findByNameContainingIgnoreCase(String name, Pageable pageable);

    List<Event> findByOrganizerId(String organizerId);
}
