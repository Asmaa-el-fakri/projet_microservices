package com.ticketflow.ticketservice.service;

import com.ticketflow.ticketservice.entities.Ticket;
import com.ticketflow.ticketservice.entities.TicketStatus;
import com.ticketflow.ticketservice.events.TicketIssuedEvent;
import com.ticketflow.ticketservice.repos.TicketRepo;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);

    private static final int MAX_QUANTITY = 50;

    private final TicketRepo repo;
    private final ApplicationEventPublisher events;
    private final SecureRandom random = new SecureRandom();

    public TicketService(TicketRepo repo, ApplicationEventPublisher events) {
        this.repo = repo;
        this.events = events;
    }

    // Idempotent : une reservation qui a deja ses billets ne produit rien. Le message Kafka peut
    // donc arriver deux fois sans creer de billets en double. L'evenement TicketIssued part apres le commit.
    @Transactional
    public List<Ticket> issueForBooking(Long bookingId, Long catalogEventId, int quantity, String ownerId) {
        if (bookingId == null || catalogEventId == null || ownerId == null || ownerId.isBlank()
                || quantity <= 0 || quantity > MAX_QUANTITY) {
            log.warn("Emission ignoree : donnees invalides (reservation {}, quantite {})", bookingId, quantity);
            return List.of();
        }
        if (repo.existsByBookingId(bookingId)) {
            log.info("Billets deja emis pour la reservation {} : message ignore", bookingId);
            return List.of();
        }
        List<Ticket> tickets = new ArrayList<>();
        for (int place = 1; place <= quantity; place++) {
            tickets.add(new Ticket(bookingId, catalogEventId, ownerId, place, newVerificationCode()));
        }
        List<Ticket> saved = repo.saveAll(tickets);
        events.publishEvent(new TicketIssuedEvent(bookingId, catalogEventId, ownerId,
                saved.stream().map(Ticket::getId).toList()));
        log.info("{} billet(s) emis pour la reservation {}", saved.size(), bookingId);
        return saved;
    }

    // Reservation annulee (FR-012) : les billets encore valides sont annules ; un billet deja utilise ne l'est pas.
    // Idempotent. Renvoie le nombre de billets annules.
    @Transactional
    public int cancelForBooking(Long bookingId) {
        int cancelled = 0;
        for (Ticket ticket : repo.findByBookingId(bookingId)) {
            if (ticket.getStatus() == TicketStatus.VALID) {
                ticket.cancel();
                repo.save(ticket);
                cancelled++;
            }
        }
        if (cancelled > 0) {
            log.info("{} billet(s) annule(s) pour la reservation {}", cancelled, bookingId);
        }
        return cancelled;
    }

    @Transactional(readOnly = true)
    public List<Ticket> mine(String ownerId) {
        return repo.findByOwnerIdOrderByIssuedAtDesc(ownerId);
    }

    // Un client ne voit que ses billets : celui d'un autre repond 404, comme s'il n'existait pas
    @Transactional(readOnly = true)
    public Ticket get(Long id, String ownerId) {
        return repo.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Billet introuvable"));
    }

    @Transactional(readOnly = true)
    public List<Ticket> forBooking(Long bookingId, String ownerId) {
        return repo.findByBookingIdAndOwnerIdOrderByPlaceNumberAsc(bookingId, ownerId);
    }

    // Controle a l'entree : renvoie l'etat du billet (valide, utilise, annule), sans donnee personnelle
    @Transactional(readOnly = true)
    public Ticket check(String code) {
        return repo.findByVerificationCode(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Billet introuvable"));
    }

    @Transactional
    public Ticket markAsUsed(Long id) {
        Ticket ticket = repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Billet introuvable"));
        if (ticket.getStatus() != TicketStatus.VALID) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Seul un billet valide peut etre utilise (etat actuel : " + ticket.getStatus() + ")");
        }
        ticket.use();
        repo.save(ticket);
        return ticket;
    }

    // Code imprevisible : 24 octets aleatoires (192 bits), 32 caracteres, aucune donnee personnelle
    private String newVerificationCode() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}