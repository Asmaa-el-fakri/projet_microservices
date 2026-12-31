package com.ticketflow.paymentservice.events;

import com.ticketflow.paymentservice.service.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "ticketflow.events.enabled", havingValue = "true", matchIfMissing = true)
public class RefundRequestListener {

    private static final Logger log = LoggerFactory.getLogger(RefundRequestListener.class);

    private static final String REFUND_REQUESTED = "RefundRequested";

    private final JsonMapper json;
    private final PaymentService payments;

    public RefundRequestListener(JsonMapper json, PaymentService payments) {
        this.json = json;
        this.payments = payments;
    }

    @KafkaListener(
            topics = "${ticketflow.kafka.topics.refund-requested:ticketflow.payment.refund-requested}",
            groupId = "${spring.kafka.consumer.group-id:payment-service}")
    public void onMessage(String payload) {
        RefundRequestMessage message;
        try {
            message = json.readValue(payload, RefundRequestMessage.class);
        } catch (RuntimeException e) {
            log.error("Demande de remboursement illisible, ignoree : {}", e.toString());
            return;
        }
        RefundRequestMessage.Data d = message.data();
        if (!REFUND_REQUESTED.equals(message.eventType()) || d == null || d.paymentId() == null
                || d.bookingId() == null || d.customerRef() == null) {
            log.warn("Demande de remboursement ignoree : contenu inattendu (type {})", message.eventType());
            return;
        }
        payments.refundForBooking(d.paymentId(), d.bookingId(), d.customerRef());
    }
}