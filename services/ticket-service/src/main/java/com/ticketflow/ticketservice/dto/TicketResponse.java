package com.ticketflow.ticketservice.dto;

import com.ticketflow.ticketservice.entities.Ticket;
import com.ticketflow.ticketservice.entities.TicketStatus;
import java.time.Instant;

public record TicketResponse(
        Long id,
        Long bookingId,
        Long catalogEventId,
        int placeNumber,
        TicketStatus status,
        String verificationCode,
        Instant issuedAt) {

    public static TicketResponse from(Ticket t) {
        return new TicketResponse(t.getId(), t.getBookingId(), t.getCatalogEventId(), t.getPlaceNumber(),
                t.getStatus(), t.getVerificationCode(), t.getIssuedAt());
    }
}