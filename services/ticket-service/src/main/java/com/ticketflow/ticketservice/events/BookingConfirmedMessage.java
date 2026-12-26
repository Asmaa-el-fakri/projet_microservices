package com.ticketflow.ticketservice.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// Format publie par booking-service (voir docs/EVENTS.md) : seuls les champs utiles sont lus
@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingConfirmedMessage(String eventId, String eventType, Data data) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Data(Long bookingId, Long catalogEventId, int quantity, String customerRef) {
    }
}