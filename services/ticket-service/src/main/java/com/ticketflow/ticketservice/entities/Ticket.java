package com.ticketflow.ticketservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

// Les contraintes d'unicite (code, reservation + place) sont dans la migration Flyway V1.
@Entity
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long bookingId;

    // Identifiant de l'evenement du catalogue (event-service)
    @Column(nullable = false)
    private Long catalogEventId;

    // "sub" du jeton Keycloak du client : identifiant opaque, aucune donnee personnelle
    @Column(nullable = false, length = 100)
    private String ownerId;

    // Une reservation de N places donne N billets numerotes de 1 a N
    @Column(nullable = false)
    private int placeNumber;

    @Column(nullable = false, length = 64)
    private String verificationCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status = TicketStatus.VALID;

    @Column(nullable = false, updatable = false)
    private Instant issuedAt = Instant.now();

    // Verrou optimiste : deux controles simultanes du meme billet ne passent pas tous les deux
    @Version
    private long version;

    protected Ticket() {
        // requis par JPA
    }

    public Ticket(Long bookingId, Long catalogEventId, String ownerId, int placeNumber, String verificationCode) {
        this.bookingId = bookingId;
        this.catalogEventId = catalogEventId;
        this.ownerId = ownerId;
        this.placeNumber = placeNumber;
        this.verificationCode = verificationCode;
    }

    public void use() {
        if (status != TicketStatus.VALID) {
            throw new IllegalStateException("Transition impossible depuis l'etat " + status);
        }
        this.status = TicketStatus.USED;
    }

    // Annulation d'un billet valide (reservation annulee, FR-012). Un billet utilise ne s'annule pas.
    public void cancel() {
        if (status != TicketStatus.VALID) {
            throw new IllegalStateException("Transition impossible depuis l'etat " + status);
        }
        this.status = TicketStatus.CANCELLED;
    }

    public Long getId() { return id; }
    public Long getBookingId() { return bookingId; }
    public Long getCatalogEventId() { return catalogEventId; }
    public String getOwnerId() { return ownerId; }
    public int getPlaceNumber() { return placeNumber; }
    public String getVerificationCode() { return verificationCode; }
    public TicketStatus getStatus() { return status; }
    public Instant getIssuedAt() { return issuedAt; }
}