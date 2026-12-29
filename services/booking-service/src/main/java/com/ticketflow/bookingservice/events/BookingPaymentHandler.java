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
    // ne rend aucune place et ne publie aucun evenement Booking*. L'evenement part apres le commit.
    // Seule exception : un paiement REUSSI qui arrive pour une reservation expiree ou annulee est rembourse.
    @Transactional
    public void applyPaymentResult(Long bookingId, Long paymentId, boolean succeeded) {
        Optional<Booking> found = repo.findById(bookingId);
        if (found.isEmpty()) {
            log.warn("Evenement de paiement ignore : reservation {} introuvable", bookingId);
            return;
        }
        Booking booking = found.get();
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            requestRefundIfPaidTooLate(booking, paymentId, succeeded);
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

    // Paiement arrive apres l'expiration (ou l'annulation) : le client ne doit pas payer pour rien.
    // La demande est idempotente cote payment-service : un message rejoue ne rembourse pas deux fois.
    private void requestRefundIfPaidTooLate(Booking booking, Long paymentId, boolean succeeded) {
        boolean closed = booking.getStatus() == BookingStatus.EXPIRED
                || booking.getStatus() == BookingStatus.CANCELLED;
        // paymentId absent : booking-service s'est arrêté entre la création du paiement et son enregistrement
        if (succeeded && closed && (booking.getPaymentId() == null || booking.getPaymentId().equals(paymentId))) {
            events.publishEvent(new RefundRequest(booking.getId(), paymentId, booking.getOwnerId(), "LATE_PAYMENT"));
            log.warn("Paiement {} recu pour la reservation {} deja {} : remboursement demande",
                    paymentId, booking.getId(), booking.getStatus());
        }
    }
}