package com.ticketflow.ticketservice.events;

import java.util.List;

// Evenement interne : TicketIssuedPublisher le transforme en message Kafka apres le commit.
public record TicketIssuedEvent(Long bookingId, Long catalogEventId, String ownerId, List<Long> ticketIds) {
}