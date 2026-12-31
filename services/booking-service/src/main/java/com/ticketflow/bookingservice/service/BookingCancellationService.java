package com.ticketflow.bookingservice.service;

import com.ticketflow.bookingservice.clients.EventClient;
import com.ticketflow.bookingservice.clients.EventView;
import com.ticketflow.bookingservice.clients.PaymentClient;
import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.repos.BookingRepo;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookingCancellationService {

    private static final Logger log = LoggerFactory.getLogger(BookingCancellationService.class);

    private final BookingRepo repo;
    private final PaymentClient paymentClient;
    private final BookingCanceller canceller;
    private final EventClient eventClient;
    private final Duration refundDeadline;

    public BookingCancellationService(BookingRepo repo,
                                      PaymentClient paymentClient,
                                      BookingCanceller canceller,
                                      EventClient eventClient,
                                      @Value("${ticketflow.bookings.refund-deadline:PT48H}") Duration refundDeadline) {
        this.repo = repo;
        this.paymentClient = paymentClient;
        this.canceller = canceller;
        this.eventClient = eventClient;
        this.refundDeadline = refundDeadline;
    }

    // Pas de @Transactional ici : on n'attend pas payment-service ni event-service dans une transaction ouverte.
    public Booking cancel(Long id, Jwt jwt) {
        String ownerId = jwt.getSubject();
        Booking booking = repo.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation introuvable"));
        return switch (booking.getStatus()) {
            case PENDING_PAYMENT -> cancelPending(booking, id, ownerId, jwt);
            case CONFIRMED -> cancelConfirmed(booking, id, ownerId);
            default -> throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette reservation ne peut plus etre annulee (etat actuel : " + booking.getStatus() + ")");
        };
    }

    private Booking cancelPending(Booking booking, Long id, String ownerId, Jwt jwt) {
        // Le paiement d'abord : c'est lui qui sait si de l'argent a deja ete encaisse.
        if (booking.getPaymentId() != null) {
            try {
                paymentClient.cancel("Bearer " + jwt.getTokenValue(), booking.getPaymentId());
            } catch (RuntimeException e) {
                throw translatePaymentError(e);
            }
        }
        try {
            return canceller.cancelPending(id);
        } catch (ObjectOptimisticLockingFailureException e) {
            // Un message de paiement a modifie la reservation en meme temps : on renvoie son etat actuel.
            log.info("Annulation de la reservation {} en conflit avec une autre mise a jour", id);
            return current(id, ownerId);
        }
    }

    // FR-012 : annulation possible jusqu'a refundDeadline avant l'evenement. Le remboursement
    // est ensuite demande a payment-service par un evenement Kafka.
    private Booking cancelConfirmed(Booking booking, Long id, String ownerId) {
        Instant eventDate = eventDate(booking.getEventId());
        if (!Instant.now().isBefore(eventDate.minus(refundDeadline))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Annulation impossible : elle n'est plus possible moins de " + refundDeadline.toHours()
                            + " heures avant l'evenement");
        }
        try {
            return canceller.cancelConfirmed(id);
        } catch (ObjectOptimisticLockingFailureException e) {
            log.info("Annulation de la reservation {} en conflit avec une autre mise a jour", id);
            return current(id, ownerId);
        }
    }

    private Booking current(Long id, String ownerId) {
        return repo.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation introuvable"));
    }

    private Instant eventDate(Long eventId) {
        try {
            EventView event = eventClient.getById(eventId);
            if (event == null || event.eventDate() == null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Impossible de verifier la date de l'evenement");
            }
            return event.eventDate();
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException e) {
            for (Throwable t = e; t != null; t = t.getCause()) {
                if (t instanceof FeignException.NotFound) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Impossible de verifier la date de l'evenement");
                }
                if (t instanceof CallNotPermittedException) {
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                            "event-service est temporairement indisponible (circuit ouvert)");
                }
            }
            log.warn("Appel a event-service en echec : {}", e.toString());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "event-service est indisponible");
        }
    }

    private ResponseStatusException translatePaymentError(RuntimeException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof FeignException.Conflict) {
                return new ResponseStatusException(HttpStatus.CONFLICT,
                        "Le paiement est deja termine : la reservation ne peut plus etre annulee ici");
            }
            if (t instanceof CallNotPermittedException) {
                log.warn("Circuit ouvert : annulation du paiement refusee");
                return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "payment-service est temporairement indisponible (circuit ouvert)");
            }
        }
        log.warn("Annulation du paiement en echec : {}", e.toString());
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "payment-service est indisponible");
    }
}