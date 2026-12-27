package com.ticketflow.bookingservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // "sub" du jeton Keycloak : le proprietaire vient du jeton, jamais de la requete
    @Column(nullable = false)
    private String ownerId;

    @Column(nullable = false)
    private Long eventId;

    @Column(nullable = false)
    private int quantity;

    // Prix fige au moment de la reservation, copie du prix de l'evenement
    @Column(precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(precision = 10, scale = 2)
    private BigDecimal totalPrice;

    private Long paymentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookingStatus status = BookingStatus.PENDING_PAYMENT;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    // Cle envoyee par le client (en-tete Idempotency-Key) : une meme cle rejouee renvoie la meme reservation
    @Column(length = 100)
    private String idempotencyKey;

    // Verrou optimiste : deux modifications simultanees (paiement et expiration) ne s'ecrasent pas
    @Version
    private long version;

    protected Booking() {
        // requis par JPA
    }

    public Booking(String ownerId, Long eventId, int quantity) {
        this.ownerId = ownerId;
        this.eventId = eventId;
        this.quantity = quantity;
    }

    public void applyPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
        this.totalPrice = unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public void attachPayment(Long paymentId) {
        this.paymentId = paymentId;
    }

    public void useIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    // Une creation qui echoue libere sa cle : le client peut reessayer avec la meme
    public void clearIdempotencyKey() {
        this.idempotencyKey = null;
    }

    public void confirm() {
        requirePending();
        this.status = BookingStatus.CONFIRMED;
    }

    public void cancel() {
        requirePending();
        this.status = BookingStatus.CANCELLED;
    }

    public void expire() {
        requirePending();
        this.status = BookingStatus.EXPIRED;
    }

    // Annulation d'une reservation deja confirmee (FR-012) : le remboursement est demande a part
    public void cancelConfirmed() {
        if (status != BookingStatus.CONFIRMED) {
            throw new IllegalStateException("Transition impossible depuis l'etat " + status);
        }
        this.status = BookingStatus.CANCELLED;
    }

    private void requirePending() {
        if (status != BookingStatus.PENDING_PAYMENT) {
            throw new IllegalStateException("Transition impossible depuis l'etat " + status);
        }
    }

    public Long getId() { return id; }
    public String getOwnerId() { return ownerId; }
    public Long getEventId() { return eventId; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getTotalPrice() { return totalPrice; }
    public Long getPaymentId() { return paymentId; }
    public BookingStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public String getIdempotencyKey() { return idempotencyKey; }
}