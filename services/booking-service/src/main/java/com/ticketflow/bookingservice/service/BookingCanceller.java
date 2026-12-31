package com.ticketflow.bookingservice.service;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.events.BookingEvent;
import com.ticketflow.bookingservice.events.RefundRequest;
import com.ticketflow.bookingservice.repos.BookingRepo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookingCanceller {

    private static final Logger log = LoggerFactory.getLogger(BookingCanceller.class);

    private final BookingRepo repo;
    private final SeatStockService stock;
    private final ApplicationEventPublisher events;

    public BookingCanceller(BookingRepo repo, SeatStockService stock, ApplicationEventPublisher events) {
        this.repo = repo;
        this.stock = stock;
        this.events = events;
    }

    // Une transaction : etat, places et evenement. Si la reservation n'est plus en attente
    // (par exemple annulee entre-temps par un message de paiement), on la renvoie telle quelle :
    // rien n'est rendu deux fois.
    @Transactional
    public Booking cancelPending(Long bookingId) {
        Booking booking = repo.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation introuvable"));
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            log.info("Annulation client sans effet : reservation {} deja {}", bookingId, booking.getStatus());
            return booking;
        }
        booking.cancel();
        repo.save(booking);
        stock.release(booking.getEventId(), booking.getQuantity());
        events.publishEvent(BookingEvent.of(BookingEvent.Type.CANCELLED, booking, "CUSTOMER"));
        log.info("Reservation {} annulee par le client : {} place(s) rendue(s)", bookingId, booking.getQuantity());
        return booking;
    }

    // Annulation d'une reservation CONFIRMEE (FR-012) : places rendues, BookingCancelled publie (ticket-service
    // annule les billets), et, si elle etait payante, demande de remboursement a payment-service (Kafka).
    // Si la reservation n'est plus confirmee, on la renvoie telle quelle : rien n'est fait deux fois.
    @Transactional
    public Booking cancelConfirmed(Long bookingId) {
        Booking booking = repo.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation introuvable"));
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            log.info("Annulation sans effet : reservation {} deja {}", bookingId, booking.getStatus());
            return booking;
        }
        booking.cancelConfirmed();
        repo.save(booking);
        stock.release(booking.getEventId(), booking.getQuantity());
        events.publishEvent(BookingEvent.of(BookingEvent.Type.CANCELLED, booking, "CUSTOMER"));
        boolean paid = booking.getPaymentId() != null && booking.getTotalPrice() != null
                && booking.getTotalPrice().signum() > 0;
        if (paid) {
            events.publishEvent(new RefundRequest(booking.getId(), booking.getPaymentId(),
                    booking.getOwnerId(), "CUSTOMER"));
        }
        log.info("Reservation confirmee {} annulee par le client : {} place(s) rendue(s), remboursement {}",
                bookingId, booking.getQuantity(), paid ? "demande" : "sans objet");
        return booking;
    }
}