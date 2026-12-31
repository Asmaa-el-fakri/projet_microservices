package com.ticketflow.notificationservice.events;

import com.ticketflow.notificationservice.service.InvalidEventException;
import com.ticketflow.notificationservice.service.NotificationService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "ticketflow.events.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    private final JsonMapper json;
    private final NotificationService service;
    private final KafkaTemplate<String, String> kafka;
    private final String dltTopic;

    public NotificationListener(
            JsonMapper json,
            NotificationService service,
            KafkaTemplate<String, String> kafka,
            @Value("${ticketflow.kafka.topics.notification-dlt:ticketflow.notification.dlt}") String dltTopic) {
        this.json = json;
        this.service = service;
        this.kafka = kafka;
        this.dltTopic = dltTopic;
    }

    @KafkaListener(
            topics = {
                    "${ticketflow.kafka.topics.booking-created:ticketflow.booking.created}",
                    "${ticketflow.kafka.topics.booking-confirmed:ticketflow.booking.confirmed}",
                    "${ticketflow.kafka.topics.booking-cancelled:ticketflow.booking.cancelled}",
                    "${ticketflow.kafka.topics.payment-succeeded:ticketflow.payment.succeeded}",
                    "${ticketflow.kafka.topics.payment-failed:ticketflow.payment.failed}",
                    "${ticketflow.kafka.topics.ticket-issued:ticketflow.ticket.issued}",
                    "${ticketflow.kafka.topics.payment-refunded:ticketflow.payment.refunded}"},
            groupId = "${spring.kafka.consumer.group-id:notification-service}")
    public void onMessage(ConsumerRecord<String, String> record) {
        EventEnvelope envelope;
        try {
            envelope = json.readValue(record.value(), EventEnvelope.class);
        } catch (RuntimeException e) {
            toDlt(record, "message illisible");
            return;
        }
        try {
            service.ingest(envelope);
        } catch (InvalidEventException e) {
            toDlt(record, e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // Le meme message traite deux fois en meme temps : la base n'en laisse passer qu'un.
            log.info("Notification deja creee pour {} (doublon concurrent)", envelope.eventId());
        }
    }

    // Un message invalide n'est jamais perdu en silence : il part dans le topic d'echec pour analyse.
    private void toDlt(ConsumerRecord<String, String> record, String reason) {
        try {
            kafka.send(dltTopic, record.key(), record.value()).whenComplete((result, error) -> {
                if (error != null) {
                    log.error("Echec d'envoi vers {} ({})", dltTopic, reason, error);
                }
            });
            log.warn("Message du topic {} envoye vers {} : {}", record.topic(), dltTopic, reason);
        } catch (RuntimeException e) {
            log.error("Echec d'envoi vers {} ({})", dltTopic, reason, e);
        }
    }
}