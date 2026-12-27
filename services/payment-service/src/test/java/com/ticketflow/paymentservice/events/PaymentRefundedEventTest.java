package com.ticketflow.paymentservice.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ticketflow.paymentservice.entities.Payment;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PaymentRefundedEventTest {

    @Test
    void aRefundedPaymentProducesAPaymentRefundedEvent() {
        Payment p = new Payment(5L, "user-1", new BigDecimal("150.00"), "MAD");
        p.succeed();
        p.refund();

        PaymentEvent event = PaymentEvent.of(p);

        assertThat(event.eventType()).isEqualTo("PaymentRefunded");
        assertThat(event.version()).isEqualTo(1);
        assertThat(event.correlationId()).isEqualTo("booking-5");
        assertThat(event.data().bookingId()).isEqualTo(5L);
        assertThat(event.data().customerRef()).isEqualTo("user-1");
        assertThat(event.data().amount()).isEqualByComparingTo("150.00");
        assertThat(event.data().reason()).isNull();
    }

    @Test
    void aPendingPaymentStillProducesNoEvent() {
        Payment p = new Payment(5L, "user-1", new BigDecimal("150.00"), "MAD");

        assertThatThrownBy(() -> PaymentEvent.of(p)).isInstanceOf(IllegalArgumentException.class);
    }
}