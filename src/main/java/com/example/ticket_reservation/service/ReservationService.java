package com.example.ticket_reservation.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataAccessException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.example.ticket_reservation.dto.ReservationRequest;
import com.example.ticket_reservation.dto.ReservationResponse;
import com.example.ticket_reservation.exception.ApiException;
import com.example.ticket_reservation.model.AppUser;
import com.example.ticket_reservation.model.Event;
import com.example.ticket_reservation.model.Reservation;
import com.example.ticket_reservation.model.ReservationStatus;
import com.example.ticket_reservation.repository.EventRepository;
import com.example.ticket_reservation.repository.ReservationRepository;
import com.example.ticket_reservation.repository.UserRepository;
import com.mongodb.client.result.UpdateResult;

@Service
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final EventService eventService;
    private final MongoTemplate mongoTemplate;

    public ReservationService(
            ReservationRepository reservationRepository,
            UserRepository userRepository,
            EventRepository eventRepository,
            EventService eventService,
            MongoTemplate mongoTemplate) {
        this.reservationRepository = reservationRepository;
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.eventService = eventService;
        this.mongoTemplate = mongoTemplate;
    }

    public ReservationResponse createReservation(ReservationRequest request, String username) {
        if (request.seats() < 1 || request.seats() > 10) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Reservations must be for 1 to 10 seats");
        }
        AppUser customer = findUser(username);
        Event event = eventService.reserveSeats(request.eventId(), request.seats());
        BigDecimal amount = event.getTicketPrice().multiply(BigDecimal.valueOf(request.seats()));
        Reservation reservation = new Reservation(
                createReservationCode(),
                customer.getId(),
                event.getId(),
                request.seats(),
                amount);

        try {
            return toResponse(reservationRepository.save(reservation));
        } catch (DataAccessException saveFailure) {
            try {
                eventService.releaseSeats(event.getId(), request.seats());
            } catch (RuntimeException rollbackFailure) {
                saveFailure.addSuppressed(rollbackFailure);
            }
            throw saveFailure;
        }
    }

    public List<ReservationResponse> getMyReservations(String username) {
        AppUser customer = findUser(username);
        return reservationRepository.findByCustomerIdOrderByCreatedAtDesc(customer.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    public List<ReservationResponse> getReservationsForAdminOrOrganizer(
            String username,
            boolean isAdmin) {
        if (isAdmin) {
            return reservationRepository.findAll().stream()
                    .map(this::toResponse)
                    .toList();
        }

        AppUser organizer = findUser(username);
        List<String> eventIds = eventRepository.findByOrganizerId(organizer.getId()).stream()
                .map(Event::getId)
                .toList();
        if (eventIds.isEmpty()) {
            return List.of();
        }
        return reservationRepository.findByEventIdIn(eventIds).stream()
                .map(this::toResponse)
                .toList();
    }

    public ReservationResponse cancelReservation(
            String reservationId,
            String username,
            boolean isAdmin) {
        Reservation existing = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Reservation not found"));
        if (!isAdmin && !isCustomerOwner(existing, username)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "You can only cancel your own reservations");
        }

        Query query = Query.query(Criteria.where("_id").is(reservationId)
                .and("status").is(ReservationStatus.CONFIRMED));
        Reservation cancelled = mongoTemplate.findAndModify(
                query,
                new Update().set("status", ReservationStatus.CANCELLED),
                FindAndModifyOptions.options().returnNew(false),
                Reservation.class);
        if (cancelled == null) {
            Reservation latest = reservationRepository.findById(reservationId)
                    .orElseThrow(() -> new ApiException(
                            HttpStatus.NOT_FOUND,
                            "Reservation not found"));
            if (latest.getStatus() == ReservationStatus.CANCELLED) {
                throw new ApiException(HttpStatus.CONFLICT, "Reservation is already cancelled");
            }
            throw new ApiException(HttpStatus.CONFLICT, "Reservation could not be cancelled");
        }

        try {
            eventService.releaseSeats(cancelled.getEventId(), cancelled.getSeats());
        } catch (ApiException | DataAccessException releaseFailure) {
            restoreConfirmedStatus(reservationId, releaseFailure);
            throw releaseFailure;
        }

        cancelled.setStatus(ReservationStatus.CANCELLED);
        return toResponse(cancelled);
    }

    private void restoreConfirmedStatus(String reservationId, RuntimeException originalFailure) {
        try {
            UpdateResult result = mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(reservationId)
                            .and("status").is(ReservationStatus.CANCELLED)),
                    new Update().set("status", ReservationStatus.CONFIRMED),
                    Reservation.class);
            if (result.getModifiedCount() == 0) {
                originalFailure.addSuppressed(
                        new IllegalStateException("Could not restore the reservation status"));
            }
        } catch (DataAccessException rollbackFailure) {
            originalFailure.addSuppressed(rollbackFailure);
        }
    }

    private AppUser findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    private boolean isCustomerOwner(Reservation reservation, String username) {
        return userRepository.findByUsername(username)
                .map(AppUser::getId)
                .filter(reservation.getCustomerId()::equals)
                .isPresent();
    }

    private String createReservationCode() {
        return "TKT-" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 8)
                .toUpperCase(Locale.ROOT);
    }

    private ReservationResponse toResponse(Reservation reservation) {
        return new ReservationResponse(
                reservation.getId(),
                reservation.getReservationCode(),
                reservation.getCustomerId(),
                reservation.getEventId(),
                reservation.getSeats(),
                reservation.getAmount(),
                reservation.getStatus(),
                reservation.getCreatedAt());
    }
}
