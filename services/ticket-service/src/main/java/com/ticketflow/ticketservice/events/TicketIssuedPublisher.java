package com.ticketflow.ticketservice.events;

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
public class TicketIssuedPublisher {

    private static final Logger log = LoggerFactory.getLogger(TicketIssuedPublisher.class);

    public static final int SCHEMA_VERSION = 1;
    public static final String EVENT_TYPE = "TicketIssued";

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
    private final String topic;

    public TicketIssuedPublisher(
            KafkaTemplate<String, String> kafka,
            JsonMapper json,
            @Value("${ticketflow.kafka.topics.ticket-issued:ticketflow.ticket.issued}") String topic) {
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
    }

    // Envoi seulement apres le commit de la base. Un echec de Kafka n'annule jamais l'emission des billets.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTicketIssued(TicketIssuedEvent event) {
        String key = String.valueOf(event.bookingId());
        try {
            String payload = json.writeValueAsString(toMessage(event));
            kafka.send(topic, key, payload).whenComplete((result, error) -> {
                if (error != null) {
                    log.error("Echec de publication de {} pour la reservation {}", EVENT_TYPE, key, error);
                } else {
                    log.info("Evenement {} publie sur {} pour la reservation {}", EVENT_TYPE, topic, key);
                }
            });
        } catch (RuntimeException e) {
            log.error("Echec de publication de {} pour la reservation {}", EVENT_TYPE, key, e);
        }
    }

    private Message toMessage(TicketIssuedEvent e) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", e.bookingId());
        data.put("catalogEventId", e.catalogEventId());
        data.put("quantity", e.ticketIds().size());
        data.put("ticketIds", e.ticketIds());
        data.put("customerRef", e.ownerId());
        return new Message(UUID.randomUUID().toString(), EVENT_TYPE, SCHEMA_VERSION, Instant.now(),
                String.valueOf(e.bookingId()), "booking-" + e.bookingId(), data);
    }
}