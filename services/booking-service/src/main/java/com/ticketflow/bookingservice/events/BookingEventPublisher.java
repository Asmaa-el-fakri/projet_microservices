package com.ticketflow.bookingservice.events;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "ticketflow.events.enabled", havingValue = "true", matchIfMissing = true)
public class BookingEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(BookingEventPublisher.class);

    public static final int SCHEMA_VERSION = 1;

    // Enveloppe commune (voir docs/EVENTS.md)
    public record Message(
            String eventId,
            String eventType,
            int version,
            Instant occurredAt,
            String aggregateId,
            String correlationId,
            Map<String, Object> data) {
    }

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final String createdTopic;
    private final String confirmedTopic;
    private final String cancelledTopic;
    private final String currency;

    public BookingEventPublisher(
            KafkaTemplate<String, String> kafka,
            JsonMapper json,
            @Value("${ticketflow.kafka.topics.booking-created:ticketflow.booking.created}") String createdTopic,
            @Value("${ticketflow.kafka.topics.booking-confirmed:ticketflow.booking.confirmed}") String confirmedTopic,
            @Value("${ticketflow.kafka.topics.booking-cancelled:ticketflow.booking.cancelled}") String cancelledTopic,
            @Value("${ticketflow.bookings.currency:MAD}") String currency) {
        this.kafka = kafka;
        this.json = json;
        this.createdTopic = createdTopic;
        this.confirmedTopic = confirmedTopic;
        this.cancelledTopic = cancelledTopic;
        this.currency = currency;
    }

    // Envoi seulement apres le commit de la base (ou tout de suite s'il n'y a pas de transaction).
    // Un echec de Kafka n'annule jamais une reservation.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onBookingEvent(BookingEvent event) {
        String key = String.valueOf(event.bookingId());
        String topic = switch (event.type()) {
            case CREATED -> createdTopic;
            case CONFIRMED -> confirmedTopic;
            case CANCELLED -> cancelledTopic;
        };
        String eventType = toMessageType(event.type());
        try {
            String payload = json.writeValueAsString(toMessage(event, eventType));
            kafka.send(topic, key, payload).whenComplete((result, error) -> {
                if (error != null) {
                    log.error("Echec de publication de {} pour la reservation {}", eventType, key, error);
                } else {
                    log.info("Evenement {} publie sur {} pour la reservation {}", eventType, topic, key);
                }
            });
        } catch (RuntimeException e) {
            log.error("Echec de publication de {} pour la reservation {}", eventType, key, e);
        }
    }

    private static String toMessageType(BookingEvent.Type type) {
        return switch (type) {
            case CREATED -> "BookingCreated";
            case CONFIRMED -> "BookingConfirmed";
            case CANCELLED -> "BookingCancelled";
        };
    }

    private Message toMessage(BookingEvent e, String eventType) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", e.bookingId());
        switch (e.type()) {
            case CREATED -> {
                data.put("catalogEventId", e.catalogEventId());
                data.put("quantity", e.quantity());
                data.put("unitPrice", e.unitPrice());
                data.put("totalPrice", e.totalPrice());
                data.put("currency", currency);
                data.put("customerRef", e.customerRef());
            }
            case CONFIRMED -> {
                data.put("catalogEventId", e.catalogEventId());
                data.put("quantity", e.quantity());
                data.put("customerRef", e.customerRef());
            }
            case CANCELLED -> {
                data.put("reason", e.reason());
                data.put("customerRef", e.customerRef());
            }
        }
        return new Message(UUID.randomUUID().toString(), eventType, SCHEMA_VERSION, Instant.now(),
                String.valueOf(e.bookingId()), "booking-" + e.bookingId(), data);
    }
}