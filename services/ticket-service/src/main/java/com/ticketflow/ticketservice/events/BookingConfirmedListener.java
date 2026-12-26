package com.ticketflow.ticketservice.events;

import com.ticketflow.ticketservice.service.TicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "ticketflow.events.enabled", havingValue = "true", matchIfMissing = true)
public class BookingConfirmedListener {

    private static final Logger log = LoggerFactory.getLogger(BookingConfirmedListener.class);

    private static final String BOOKING_CONFIRMED = "BookingConfirmed";

    private final JsonMapper json;
    private final TicketService tickets;

    public BookingConfirmedListener(JsonMapper json, TicketService tickets) {
        this.json = json;
        this.tickets = tickets;
    }

    @KafkaListener(
            topics = "${ticketflow.kafka.topics.booking-confirmed:ticketflow.booking.confirmed}",
            groupId = "${spring.kafka.consumer.group-id:ticket-service}")
    public void onMessage(String payload) {
        BookingConfirmedMessage message;
        try {
            message = json.readValue(payload, BookingConfirmedMessage.class);
        } catch (RuntimeException e) {
            log.error("Message de reservation illisible, ignore : {}", e.toString());
            return;
        }
        if (!BOOKING_CONFIRMED.equals(message.eventType()) || message.data() == null) {
            log.warn("Message ignore : type {} inattendu", message.eventType());
            return;
        }
        BookingConfirmedMessage.Data d = message.data();
        try {
            tickets.issueForBooking(d.bookingId(), d.catalogEventId(), d.quantity(), d.customerRef());
        } catch (DataIntegrityViolationException e) {
            // Le meme message traite deux fois en meme temps : la base n'en laisse passer qu'un.
            log.info("Billets deja emis pour la reservation {} (doublon concurrent)", d.bookingId());
        }
    }
}