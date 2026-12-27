package com.ticketflow.bookingservice.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class RefundRequestPublisherTest {

    @Mock
    KafkaTemplate<String, String> kafka;

    RefundRequestPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new RefundRequestPublisher(kafka, JsonMapper.builder().build(), "t.refund");
    }

    private static RefundRequest request() {
        return new RefundRequest(42L, 9L, "user-1", "CUSTOMER");
    }

    @Test
    void publishesTheRequestOnTheRefundTopicWithTheBookingAsKey() {
        when(kafka.send(eq("t.refund"), eq("42"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.onRefundRequest(request());

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(eq("t.refund"), eq("42"), payload.capture());
        assertThat(payload.getValue())
                .contains("\"eventType\":\"RefundRequested\"")
                .contains("\"correlationId\":\"booking-42\"")
                .contains("\"bookingId\":42")
                .contains("\"paymentId\":9")
                .contains("\"reason\":\"CUSTOMER\"");
    }

    @Test
    void theMessageCarriesOnlyIdentifiers() {
        when(kafka.send(eq("t.refund"), eq("42"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.onRefundRequest(request());

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(eq("t.refund"), eq("42"), payload.capture());
        assertThat(payload.getValue()).contains("\"customerRef\":\"user-1\"")
                .doesNotContain("amount").doesNotContain("email");
    }

    @Test
    void aKafkaFailureNeverPropagates() {
        when(kafka.send(anyString(), anyString(), anyString())).thenThrow(new RuntimeException("kafka down"));

        assertThatCode(() -> publisher.onRefundRequest(request())).doesNotThrowAnyException();
    }
}