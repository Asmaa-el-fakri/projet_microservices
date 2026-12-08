package com.ticketflow.bookingservice.events;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.repos.BookingRepo;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingPaymentHandler {

    private static final Logger log = LoggerFactory.getLogger(BookingPaymentHandler.class);

    private final BookingRepo repo;

    public BookingPaymentHandler(BookingRepo repo) {
        this.repo = repo;
    }

    // Idempotent : un message recu deux fois, ou pour une reservation deja terminee, ne change rien.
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
        }
        repo.save(booking);
        log.info("Reservation {} passee a {}", bookingId, booking.getStatus());
    }
}