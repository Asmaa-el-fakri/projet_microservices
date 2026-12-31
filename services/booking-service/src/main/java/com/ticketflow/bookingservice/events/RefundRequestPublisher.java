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
public class RefundRequestPublisher {

    private static final Logger log = LoggerFactory.getLogger(RefundRequestPublisher.class);

    public static final int SCHEMA_VERSION = 1;
    public static final String EVENT_TYPE = "RefundRequested";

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

    public RefundRequestPublisher(
            KafkaTemplate<String, String> kafka,
            JsonMapper json,
            @Value("${ticketflow.kafka.topics.refund-requested:ticketflow.payment.refund-requested}") String topic) {
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
    }

    // Envoi seulement apres le commit de la base (ou tout de suite s'il n'y a pas de transaction).
    // Un echec de Kafka n'annule jamais l'annulation de la reservation (limite connue : pas d'outbox).
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRefundRequest(RefundRequest request) {
        String key = String.valueOf(request.bookingId());
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("bookingId", request.bookingId());
            data.put("paymentId", request.paymentId());
            data.put("customerRef", request.customerRef());
            data.put("reason", request.reason());
            Message message = new Message(UUID.randomUUID().toString(), EVENT_TYPE, SCHEMA_VERSION, Instant.now(),
                    String.valueOf(request.paymentId()), "booking-" + request.bookingId(), data);
            kafka.send(topic, key, json.writeValueAsString(message)).whenComplete((result, error) -> {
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
}