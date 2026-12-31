package com.ticketflow.bookingservice.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "ticketflow.events.enabled", havingValue = "true", matchIfMissing = true)
public class PaymentEventListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventListener.class);

    private final JsonMapper json;
    private final BookingPaymentHandler handler;

    public PaymentEventListener(JsonMapper json, BookingPaymentHandler handler) {
        this.json = json;
        this.handler = handler;
    }

    @KafkaListener(
            topics = {
                    "${ticketflow.kafka.topics.payment-succeeded:ticketflow.payment.succeeded}",
                    "${ticketflow.kafka.topics.payment-failed:ticketflow.payment.failed}"},
            groupId = "${spring.kafka.consumer.group-id:booking-service}")
    public void onPaymentEvent(String payload) {
        PaymentEventMessage message;
        try {
            message = json.readValue(payload, PaymentEventMessage.class);
        } catch (RuntimeException e) {
            log.error("Message de paiement illisible, ignore : {}", e.toString());
            return;
        }
        if (message.data() == null || message.data().bookingId() == null) {
            log.warn("Message de paiement sans bookingId, ignore");
            return;
        }
        boolean succeeded = "PaymentSucceeded".equals(message.eventType());
        if (!succeeded && !"PaymentFailed".equals(message.eventType())) {
            log.warn("Type d'evenement inconnu, ignore : {}", message.eventType());
            return;
        }
        handler.applyPaymentResult(message.data().bookingId(), message.data().paymentId(), succeeded);
    }
}