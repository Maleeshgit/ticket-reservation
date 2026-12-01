package com.example.ticket_reservation.service;

import java.util.List;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.example.ticket_reservation.dto.EventRequest;
import com.example.ticket_reservation.dto.EventResponse;
import com.example.ticket_reservation.exception.ApiException;
import com.example.ticket_reservation.model.AppUser;
import com.example.ticket_reservation.model.Event;
import com.example.ticket_reservation.repository.EventRepository;
import com.example.ticket_reservation.repository.ReservationRepository;
import com.example.ticket_reservation.repository.UserRepository;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;

@Service
public class EventService {

    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final ReservationRepository reservationRepository;
    private final MongoTemplate mongoTemplate;

    public EventService(
            EventRepository eventRepository,
            UserRepository userRepository,
            ReservationRepository reservationRepository,
            MongoTemplate mongoTemplate) {
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.reservationRepository = reservationRepository;
        this.mongoTemplate = mongoTemplate;
    }

    public List<EventResponse> getEvents() {
        return eventRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    public EventResponse getEvent(String eventId) {
        return toResponse(findEvent(eventId));
    }

    public EventResponse createEvent(EventRequest request, String organizerUsername) {
        AppUser organizer = userRepository.findByUsername(organizerUsername)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
        Event event = new Event(
                request.name(),
                request.description(),
                request.venue(),
                request.eventDate(),
                request.totalSeats(),
                request.ticketPrice(),
                organizer.getId());
        return toResponse(eventRepository.save(event));
    }

    public EventResponse updateEvent(
            String eventId,
            EventRequest request,
            String username,
            boolean isAdmin) {
        Event event = findEvent(eventId);
        if (!isAdmin && !isOwner(event, username)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only edit your own events");
        }

        int soldSeats = event.getTotalSeats() - event.getAvailableSeats();
        if (request.totalSeats() < soldSeats) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Total seats cannot be less than the number already reserved");
        }

        int newAvailableSeats = request.totalSeats() - soldSeats;
        Query query = Query.query(Criteria.where("_id").is(eventId)
                .and("totalSeats").is(event.getTotalSeats())
                .and("availableSeats").is(event.getAvailableSeats()));
        Update update = new Update()
                .set("name", request.name())
                .set("description", request.description())
                .set("venue", request.venue())
                .set("eventDate", request.eventDate())
                .set("totalSeats", request.totalSeats())
                .set("availableSeats", newAvailableSeats)
                .set("ticketPrice", request.ticketPrice());
        UpdateResult result = mongoTemplate.updateFirst(query, update, Event.class);
        if (result.getMatchedCount() == 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "The event changed while you were editing it; reload and try again");
        }
        return toResponse(findEvent(eventId));
    }

    public void deleteEvent(String eventId) {
        Event event = findEvent(eventId);
        if (reservationRepository.existsByEventId(eventId)
                || event.getAvailableSeats() != event.getTotalSeats()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "An event with reservations cannot be deleted");
        }

        Query query = Query.query(Criteria.where("_id").is(eventId)
                .and("totalSeats").is(event.getTotalSeats())
                .and("availableSeats").is(event.getAvailableSeats()));
        DeleteResult result = mongoTemplate.remove(query, Event.class);
        if (result.getDeletedCount() == 0) {
            if (!eventRepository.existsById(eventId)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Event not found");
            }
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "The event changed while it was being deleted");
        }
    }

    public Event reserveSeats(String eventId, int seats) {
        Event event = findEvent(eventId);
        if (seats < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "At least one seat must be reserved");
        }

        Query query = Query.query(Criteria.where("_id").is(eventId)
                .and("availableSeats").gte(seats));
        UpdateResult result = mongoTemplate.updateFirst(
                query,
                new Update().inc("availableSeats", -seats),
                Event.class);
        if (result.getMatchedCount() == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Not enough seats are available");
        }

        event.setAvailableSeats(event.getAvailableSeats() - seats);
        return event;
    }

    public void releaseSeats(String eventId, int seats) {
        Event event = findEvent(eventId);
        if (seats < 1) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot release an invalid number of seats");
        }

        Query query = Query.query(Criteria.where("_id").is(eventId)
                .and("totalSeats").is(event.getTotalSeats())
                .and("availableSeats").lte(event.getTotalSeats() - seats));
        UpdateResult result = mongoTemplate.updateFirst(
                query,
                new Update().inc("availableSeats", seats),
                Event.class);
        if (result.getMatchedCount() == 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Event seat counts changed; seats could not be released");
        }
    }

    private Event findEvent(String eventId) {
        return eventRepository.findById(eventId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Event not found"));
    }

    private boolean isOwner(Event event, String username) {
        return userRepository.findByUsername(username)
                .map(AppUser::getId)
                .filter(event.getOrganizerId()::equals)
                .isPresent();
    }

    private EventResponse toResponse(Event event) {
        return new EventResponse(
                event.getId(),
                event.getName(),
                event.getDescription(),
                event.getVenue(),
                event.getEventDate(),
                event.getTotalSeats(),
                event.getAvailableSeats(),
                event.getTicketPrice(),
                event.getOrganizerId());
    }
}
