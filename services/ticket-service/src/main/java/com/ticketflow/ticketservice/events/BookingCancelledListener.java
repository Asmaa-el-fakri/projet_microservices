package com.ticketflow.ticketservice.events;

import com.ticketflow.ticketservice.service.TicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "ticketflow.events.enabled", havingValue = "true", matchIfMissing = true)
public class BookingCancelledListener {

    private static final Logger log = LoggerFactory.getLogger(BookingCancelledListener.class);

    private static final String BOOKING_CANCELLED = "BookingCancelled";

    private final JsonMapper json;
    private final TicketService tickets;

    public BookingCancelledListener(JsonMapper json, TicketService tickets) {
        this.json = json;
        this.tickets = tickets;
    }

    @KafkaListener(
            topics = "${ticketflow.kafka.topics.booking-cancelled:ticketflow.booking.cancelled}",
            groupId = "${spring.kafka.consumer.group-id:ticket-service}")
    public void onMessage(String payload) {
        BookingCancelledMessage message;
        try {
            message = json.readValue(payload, BookingCancelledMessage.class);
        } catch (RuntimeException e) {
            log.error("Message d'annulation illisible, ignore : {}", e.toString());
            return;
        }
        if (!BOOKING_CANCELLED.equals(message.eventType()) || message.data() == null
                || message.data().bookingId() == null) {
            log.warn("Message ignore : type {} ou contenu inattendu", message.eventType());
            return;
        }
        tickets.cancelForBooking(message.data().bookingId());
    }
}