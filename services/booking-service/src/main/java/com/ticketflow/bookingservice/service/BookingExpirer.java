package com.ticketflow.bookingservice.service;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.events.BookingEvent;
import com.ticketflow.bookingservice.repos.BookingRepo;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingExpirer {

    private static final Logger log = LoggerFactory.getLogger(BookingExpirer.class);

    private final BookingRepo repo;
    private final SeatStockService stock;
    private final ApplicationEventPublisher events;

    public BookingExpirer(BookingRepo repo, SeatStockService stock, ApplicationEventPublisher events) {
        this.repo = repo;
        this.stock = stock;
        this.events = events;
    }

    // Une transaction par reservation. Renvoie true si la reservation a expire.
    // Si un paiement la modifie en meme temps, le verrou optimiste (colonne version)
    // fait echouer cette transaction : la tache reessaie au prochain passage.
    @Transactional
    public boolean expire(Long bookingId) {
        Optional<Booking> found = repo.findById(bookingId);
        if (found.isEmpty()) {
            return false;
        }
        Booking booking = found.get();
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            log.info("Expiration ignoree : reservation {} deja {}", bookingId, booking.getStatus());
            return false;
        }
        booking.expire();
        repo.save(booking);
        stock.release(booking.getEventId(), booking.getQuantity());
        events.publishEvent(BookingEvent.of(BookingEvent.Type.CANCELLED, booking, "EXPIRED"));
        log.info("Reservation {} expiree : {} place(s) rendue(s)", bookingId, booking.getQuantity());
        return true;
    }
}