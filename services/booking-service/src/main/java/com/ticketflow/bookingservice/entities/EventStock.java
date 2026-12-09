package com.ticketflow.bookingservice.entities;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// Places retenues (en attente de paiement ou confirmees) pour un evenement du catalogue.
@Entity
@Table(name = "event_stock")
public class EventStock {

    @Id
    private Long eventId;

    private int reserved;

    protected EventStock() {
        // requis par JPA
    }

    public EventStock(Long eventId) {
        this.eventId = eventId;
    }

    public Long getEventId() { return eventId; }
    public int getReserved() { return reserved; }
}