package com.ticketflow.paymentservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.paymentservice.entities.Payment;
import com.ticketflow.paymentservice.entities.PaymentStatus;
import com.ticketflow.paymentservice.events.PaymentEvent;
import com.ticketflow.paymentservice.repos.PaymentRepo;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class PaymentRefundTest {

    @Mock
    PaymentRepo repo;

    @Mock
    ApplicationEventPublisher events;

    PaymentService service;

    @BeforeEach
    void setUp() {
        service = new PaymentService(repo, events, true);
    }

    private static Payment succeededPayment() {
        Payment p = new Payment(5L, "user-1", new BigDecimal("150.00"), "MAD");
        p.succeed();
        return p;
    }

    @Test
    void refundsASucceededPaymentAndPublishesAnEvent() {
        Payment p = succeededPayment();
        when(repo.findById(9L)).thenReturn(Optional.of(p));

        boolean refunded = service.refundForBooking(9L, 5L, "user-1");

        assertThat(refunded).isTrue();
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        verify(events).publishEvent(any(PaymentEvent.class));
    }

    @Test
    void aPaymentAlreadyRefundedIsIgnored() {
        Payment p = succeededPayment();
        p.refund();
        when(repo.findById(9L)).thenReturn(Optional.of(p));

        assertThat(service.refundForBooking(9L, 5L, "user-1")).isFalse();

        verifyNoInteractions(events);
    }

    @Test
    void aPaymentThatDidNotSucceedIsNotRefunded() {
        Payment p = new Payment(5L, "user-1", new BigDecimal("150.00"), "MAD");
        when(repo.findById(9L)).thenReturn(Optional.of(p));

        assertThat(service.refundForBooking(9L, 5L, "user-1")).isFalse();

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verifyNoInteractions(events);
    }

    @Test
    void aPaymentOfAnotherBookingIsIgnored() {
        Payment p = succeededPayment();
        when(repo.findById(9L)).thenReturn(Optional.of(p));

        assertThat(service.refundForBooking(9L, 99L, "user-1")).isFalse();

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        verifyNoInteractions(events);
    }

    @Test
    void aPaymentOfAnotherCustomerIsIgnored() {
        Payment p = succeededPayment();
        when(repo.findById(9L)).thenReturn(Optional.of(p));

        assertThat(service.refundForBooking(9L, 5L, "someone-else")).isFalse();

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        verifyNoInteractions(events);
    }

    @Test
    void anUnknownPaymentIsIgnored() {
        when(repo.findById(9L)).thenReturn(Optional.empty());

        assertThat(service.refundForBooking(9L, 5L, "user-1")).isFalse();

        verifyNoInteractions(events);
    }
}