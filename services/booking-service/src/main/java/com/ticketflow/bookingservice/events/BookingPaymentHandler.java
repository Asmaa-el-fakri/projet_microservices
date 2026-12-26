package com.ticketflow.bookingservice.events;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.repos.BookingRepo;
import com.ticketflow.bookingservice.service.SeatStockService;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingPaymentHandler {

    private static final Logger log = LoggerFactory.getLogger(BookingPaymentHandler.class);

    private final BookingRepo repo;
    private final SeatStockService stock;
    private final ApplicationEventPublisher events;

    public BookingPaymentHandler(BookingRepo repo, SeatStockService stock, ApplicationEventPublisher events) {
        this.repo = repo;
        this.stock = stock;
        this.events = events;
    }

    // Idempotent : un message recu deux fois, ou pour une reservation deja terminee, ne change rien,
    // ne rend aucune place et ne publie rien. L'evenement Booking* part apres le commit.
    @Transactional
    public void applyPaymentResult(Long bookingId, Long paymentId, boolean succeeded) {
        Optional<Booking> found = repo.findById(bookingId);
        if (found.isEmpty()) {
            log.warn("Evenement de paiement ignore : reservation {} introuvable", bookingId);
            return;
        }
        Booking booking = found.get();
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            log.info("Evenement de paiement ignore : reservation {} deja {}", bookingId, booking.getStatus());
            return;
        }
        if (booking.getPaymentId() == null || !booking.getPaymentId().equals(paymentId)) {
            log.warn("Evenement de paiement ignore : paiement {} ne correspond pas a la reservation {}",
                    paymentId, bookingId);
            return;
        }
        if (succeeded) {
            booking.confirm();
        } else {
            booking.cancel();
            stock.release(booking.getEventId(), booking.getQuantity());
        }
        repo.save(booking);
        log.info("Reservation {} passee a {}", bookingId, booking.getStatus());

        if (succeeded) {
            events.publishEvent(BookingEvent.of(BookingEvent.Type.CONFIRMED, booking, null));
        } else {
            events.publishEvent(BookingEvent.of(BookingEvent.Type.CANCELLED, booking, "PAYMENT_FAILED"));
        }
    }
}