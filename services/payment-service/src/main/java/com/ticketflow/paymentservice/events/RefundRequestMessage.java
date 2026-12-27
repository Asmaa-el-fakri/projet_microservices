package com.ticketflow.paymentservice.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// Format publie par booking-service (voir docs/EVENTS.md) : seuls les champs utiles sont lus
@JsonIgnoreProperties(ignoreUnknown = true)
public record RefundRequestMessage(String eventId, String eventType, Data data) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Data(Long bookingId, Long paymentId, String customerRef, String reason) {
    }
}