package com.ticketflow.bookingservice.service;

import com.ticketflow.bookingservice.clients.PaymentClient;
import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.repos.BookingRepo;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    public BookingCancellationService(BookingRepo repo, PaymentClient paymentClient, BookingCanceller canceller) {
        this.repo = repo;
        this.paymentClient = paymentClient;
        this.canceller = canceller;
    }

    // Pas de @Transactional ici : on n'attend pas payment-service dans une transaction ouverte.
    public Booking cancel(Long id, Jwt jwt) {
        String ownerId = jwt.getSubject();
        Booking booking = repo.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation introuvable"));

        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Seule une reservation en attente de paiement peut etre annulee (etat actuel : "
                            + booking.getStatus() + ")");
        }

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
            return repo.findByIdAndOwnerId(id, ownerId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation introuvable"));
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