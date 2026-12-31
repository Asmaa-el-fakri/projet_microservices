package com.ticketflow.ticketservice.dto;

import com.ticketflow.ticketservice.entities.Ticket;
import com.ticketflow.ticketservice.entities.TicketStatus;

public record TicketCheckResponse(
        Long id,
        Long bookingId,
        Long catalogEventId,
        int placeNumber,
        TicketStatus status,
        boolean valid) {

    public static TicketCheckResponse from(Ticket t) {
        return new TicketCheckResponse(t.getId(), t.getBookingId(), t.getCatalogEventId(), t.getPlaceNumber(),
                t.getStatus(), t.getStatus() == TicketStatus.VALID);
    }
}