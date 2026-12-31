package com.ticketflow.paymentservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.paymentservice.entities.Payment;
import com.ticketflow.paymentservice.entities.PaymentStatus;
import com.ticketflow.paymentservice.events.PaymentEvent;
import com.ticketflow.paymentservice.exceptions.PaymentRuleException;
import com.ticketflow.paymentservice.repos.PaymentRepo;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class PaymentServiceCancelTest {

    @Mock
    PaymentRepo repo;

    @Mock
    ApplicationEventPublisher events;

    PaymentService service;

    @BeforeEach
    void setUp() {
        service = new PaymentService(repo, events, true);
    }

    private static Payment pendingPayment() {
        return new Payment(5L, "user-1", new BigDecimal("150.00"), "MAD");
    }

    @Test
    void cancelsAPendingPaymentAndPublishesAnEvent() {
        Payment p = pendingPayment();
        when(repo.findByIdAndOwnerId(9L, "user-1")).thenReturn(Optional.of(p));

        Payment result = service.cancel(9L, "user-1");

        assertThat(result.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        verify(events).publishEvent(any(PaymentEvent.class));
    }

    @Test
    void aSucceededPaymentCannotBeCancelled() {
        Payment p = pendingPayment();
        p.succeed();
        when(repo.findByIdAndOwnerId(9L, "user-1")).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.cancel(9L, "user-1"))
                .isInstanceOf(PaymentRuleException.class);

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        verifyNoInteractions(events);
    }

    @Test
    void thePaymentOfAnotherCustomerAnswers404() {
        when(repo.findByIdAndOwnerId(9L, "other")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancel(9L, "other"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));

        verifyNoInteractions(events);
    }
}