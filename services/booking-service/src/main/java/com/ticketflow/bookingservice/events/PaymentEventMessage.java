package com.ticketflow.bookingservice.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// Format publie par payment-service (voir docs/EVENTS.md) : seuls les champs utiles sont lus
@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentEventMessage(String eventId, String eventType, Data data) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Data(Long paymentId, Long bookingId, String reason) {
    }
}