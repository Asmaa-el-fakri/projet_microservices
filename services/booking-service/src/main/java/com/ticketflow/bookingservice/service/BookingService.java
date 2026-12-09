package com.ticketflow.bookingservice.service;

import com.ticketflow.bookingservice.clients.EventClient;
import com.ticketflow.bookingservice.clients.EventView;
import com.ticketflow.bookingservice.clients.PaymentClient;
import com.ticketflow.bookingservice.clients.PaymentCreateRequest;
import com.ticketflow.bookingservice.clients.PaymentView;
import com.ticketflow.bookingservice.dto.BookingRequest;
import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.events.BookingEvent;
import com.ticketflow.bookingservice.repos.BookingRepo;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final BookingRepo repo;
    private final EventClient eventClient;
    private final PaymentClient paymentClient;
    private final SeatStockService stock;
    private final ApplicationEventPublisher events;
    private final String currency;

    public BookingService(BookingRepo repo,
                          EventClient eventClient,
                          PaymentClient paymentClient,
                          SeatStockService stock,
                          ApplicationEventPublisher events,
                          @Value("${ticketflow.bookings.currency:MAD}") String currency) {
        this.repo = repo;
        this.eventClient = eventClient;
        this.paymentClient = paymentClient;
        this.stock = stock;
        this.events = events;
        this.currency = currency;
    }

    // Pas de @Transactional ici : on ne garde pas de transaction ouverte pendant
    // l'attente des reponses d'event-service et de payment-service.
    // Chaque operation a sa propre transaction : les evenements partent apres le commit.
    public Booking create(BookingRequest r, Jwt jwt) {
        EventView event = fetchEvent(r.eventId());
        log.info("Reservation pour l'evenement {} ({})", event.id(), event.title());

        // FR-008 : les places sont retenues de facon atomique, avant tout enregistrement.
        stock.reserve(r.eventId(), r.quantity(), event.capacity());

        Booking booking;
        try {
            booking = new Booking(jwt.getSubject(), r.eventId(), r.quantity());
            booking.applyPrice(event.price());
            booking = repo.save(booking);
        } catch (RuntimeException e) {
            stock.release(r.eventId(), r.quantity());
            throw e;
        }

        // Evenement gratuit : aucun paiement a demander, la reservation est confirmee
        if (booking.getTotalPrice().signum() == 0) {
            booking.confirm();
            booking = repo.save(booking);
            events.publishEvent(BookingEvent.of(BookingEvent.Type.CONFIRMED, booking, null));
            return booking;
        }

        PaymentView payment;
        try {
            payment = paymentClient.create("Bearer " + jwt.getTokenValue(),
                    new PaymentCreateRequest(booking.getId(), booking.getTotalPrice(), currency));
        } catch (RuntimeException e) {
            // Pas de fausse reservation : sans paiement cree, la reservation est annulee
            // et ses places sont rendues. Aucun evenement : personne n'a jamais ete
            // informe de cette reservation.
            booking.cancel();
            repo.save(booking);
            stock.release(booking.getEventId(), booking.getQuantity());
            throw translatePaymentError(e);
        }
        booking.attachPayment(payment.id());
        booking = repo.save(booking);
        events.publishEvent(BookingEvent.of(BookingEvent.Type.CREATED, booking, null));
        return booking;
    }

    private EventView fetchEvent(Long eventId) {
        try {
            return eventClient.getById(eventId);
        } catch (RuntimeException e) {
            // Le circuit breaker enveloppe l'erreur d'origine (NoFallbackAvailableException) :
            // on remonte la chaine des causes pour retrouver la vraie exception.
            for (Throwable t = e; t != null; t = t.getCause()) {
                if (t instanceof FeignException.NotFound) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Evenement " + eventId + " introuvable");
                }
                if (t instanceof CallNotPermittedException) {
                    log.warn("Circuit ouvert : appel a event-service refuse");
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                            "event-service est temporairement indisponible (circuit ouvert)");
                }
            }
            log.warn("Appel a event-service en echec : {}", e.toString());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "event-service est indisponible");
        }
    }

    private ResponseStatusException translatePaymentError(RuntimeException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof FeignException.Conflict) {
                return new ResponseStatusException(HttpStatus.CONFLICT,
                        "Un paiement existe deja pour cette reservation");
            }
            if (t instanceof CallNotPermittedException) {
                log.warn("Circuit ouvert : appel a payment-service refuse");
                return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "payment-service est temporairement indisponible (circuit ouvert)");
            }
        }
        log.warn("Appel a payment-service en echec : {}", e.toString());
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "payment-service est indisponible");
    }

    // Un client ne voit que ses reservations : celle d'un autre repond 404, comme si elle n'existait pas
    @Transactional(readOnly = true)
    public Booking get(Long id, String ownerId) {
        return repo.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation introuvable"));
    }

    @Transactional(readOnly = true)
    public List<Booking> listMine(String ownerId) {
        return repo.findByOwnerIdOrderByCreatedAtDesc(ownerId);
    }
}