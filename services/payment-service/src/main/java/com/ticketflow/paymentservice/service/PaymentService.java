package com.ticketflow.paymentservice.service;

import com.ticketflow.paymentservice.dto.PaymentRequest;
import com.ticketflow.paymentservice.dto.SimulationRequest.Outcome;
import com.ticketflow.paymentservice.entities.Payment;
import com.ticketflow.paymentservice.entities.PaymentStatus;
import com.ticketflow.paymentservice.events.PaymentEvent;
import com.ticketflow.paymentservice.exceptions.PaymentRuleException;
import com.ticketflow.paymentservice.repos.PaymentRepo;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private static final String DEFAULT_CURRENCY = "MAD";

    private final PaymentRepo repo;
    private final ApplicationEventPublisher events;
    private final boolean simulationEnabled;

    public PaymentService(PaymentRepo repo,
                          ApplicationEventPublisher events,
                          @Value("${ticketflow.payments.simulation-enabled:true}") boolean simulationEnabled) {
        this.repo = repo;
        this.events = events;
        this.simulationEnabled = simulationEnabled;
    }

    @Transactional
    public Payment create(PaymentRequest request, String ownerId) {
        // Un seul paiement actif (en attente ou reussi) par reservation
        if (repo.existsByBookingIdAndStatusIn(request.bookingId(),
                List.of(PaymentStatus.PENDING, PaymentStatus.SUCCEEDED))) {
            throw new PaymentRuleException(
                    "Un paiement est deja en cours ou reussi pour la reservation " + request.bookingId());
        }
        String currency = request.currency() == null ? DEFAULT_CURRENCY : request.currency();
        return repo.save(new Payment(request.bookingId(), ownerId, request.amount(), currency));
    }

    @Transactional(readOnly = true)
    public Payment get(Long id, String ownerId) {
        return findOwned(id, ownerId);
    }

    // Annulation demandee par le proprietaire (via booking-service). Un paiement deja termine
    // (reussi, echoue ou annule) ne peut plus etre annule : PaymentRuleException, soit un 409.
    // Contrairement a simulate, cette operation reste active en production.
    @Transactional
    public Payment cancel(Long id, String ownerId) {
        Payment payment = findOwned(id, ownerId);
        payment.cancel();
        events.publishEvent(PaymentEvent.of(payment));
        return payment;
    }

    // Remboursement demande par booking-service (evenement Kafka RefundRequested) : annulation d'une
    // reservation confirmee, ou paiement arrive apres l'expiration. Idempotent : un paiement deja rembourse,
    // ou pas reussi, ne change pas. Les identifiants doivent correspondre (reservation et proprietaire).
    // Renvoie true seulement si un remboursement vient d'etre effectue.
    @Transactional
    public boolean refundForBooking(Long paymentId, Long bookingId, String ownerId) {
        Optional<Payment> found = repo.findById(paymentId);
        if (found.isEmpty()) {
            log.warn("Remboursement ignore : paiement {} introuvable", paymentId);
            return false;
        }
        Payment payment = found.get();
        if (!payment.getBookingId().equals(bookingId) || !payment.getOwnerId().equals(ownerId)) {
            log.warn("Remboursement ignore : le paiement {} ne correspond pas a la reservation {}",
                    paymentId, bookingId);
            return false;
        }
        if (payment.getStatus() == PaymentStatus.REFUNDED) {
            log.info("Remboursement ignore : paiement {} deja rembourse", paymentId);
            return false;
        }
        if (payment.getStatus() != PaymentStatus.SUCCEEDED) {
            log.warn("Remboursement ignore : paiement {} dans l'etat {}", paymentId, payment.getStatus());
            return false;
        }
        payment.refund();
        events.publishEvent(PaymentEvent.of(payment));
        log.info("Paiement {} rembourse (reservation {})", paymentId, bookingId);
        return true;
    }

    @Transactional
    public Payment simulate(Long id, String ownerId, Outcome outcome) {
        if (!simulationEnabled) {
            throw notFound();
        }
        Payment payment = findOwned(id, ownerId);
        PaymentStatus before = payment.getStatus();
        switch (outcome) {
            case SUCCESS -> payment.succeed();
            case FAILURE -> payment.fail();
            case CANCEL -> payment.cancel();
        }
        // L'evenement n'est publie que si le statut a vraiment change.
        // Il part sur Kafka apres le commit de la base (voir KafkaPaymentEventPublisher).
        if (payment.getStatus() != before) {
            events.publishEvent(PaymentEvent.of(payment));
        }
        return payment;
    }

    // Le paiement d'un autre client repond 404 : on ne revele pas son existence
    private Payment findOwned(Long id, String ownerId) {
        return repo.findByIdAndOwnerId(id, ownerId).orElseThrow(PaymentService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found");
    }
}