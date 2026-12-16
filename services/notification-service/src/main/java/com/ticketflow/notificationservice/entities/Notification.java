package com.ticketflow.notificationservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

// La contrainte d'unicite sur event_id est dans la migration Flyway V1.
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Identifiant du message Kafka : sert a ne jamais notifier deux fois le meme evenement
    @Column(nullable = false, length = 64)
    private String eventId;

    @Column(nullable = false, length = 50)
    private String eventType;

    // "sub" du jeton Keycloak du client concerne : identifiant opaque, aucune donnee personnelle
    @Column(nullable = false, length = 100)
    private String ownerId;

    private Long bookingId;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 500)
    private String message;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    private Instant readAt;

    protected Notification() {
        // requis par JPA
    }

    public Notification(String eventId, String eventType, String ownerId, Long bookingId,
                        String title, String message) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.ownerId = ownerId;
        this.bookingId = bookingId;
        this.title = title;
        this.message = message;
    }

    public void markRead() {
        if (readAt == null) {
            readAt = Instant.now();
        }
    }

    public boolean isRead() { return readAt != null; }

    public Long getId() { return id; }
    public String getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public String getOwnerId() { return ownerId; }
    public Long getBookingId() { return bookingId; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
}