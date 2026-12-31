package com.ticketflow.bookingservice.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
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
class BookingEventPublisherTest {

    @Mock
    KafkaTemplate<String, String> kafka;

    BookingEventPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new BookingEventPublisher(kafka, JsonMapper.builder().build(),
                "t.created", "t.confirmed", "t.cancelled", "MAD");
    }

    private static BookingEvent event(BookingEvent.Type type, String reason) {
        return new BookingEvent(type, 42L, 2L, 3, new BigDecimal("150.00"),
                new BigDecimal("450.00"), "user-1", reason);
    }

    @Test
    void bookingCreatedGoesToTheCreatedTopic() {
        when(kafka.send(eq("t.created"), eq("42"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.onBookingEvent(event(BookingEvent.Type.CREATED, null));

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(eq("t.created"), eq("42"), payload.capture());
        assertThat(payload.getValue())
                .contains("\"eventType\":\"BookingCreated\"")
                .contains("\"correlationId\":\"booking-42\"")
                .contains("\"bookingId\":42")
                .contains("\"currency\":\"MAD\"")
                .contains("\"customerRef\":\"user-1\"");
    }

    @Test
    void bookingConfirmedGoesToTheConfirmedTopic() {
        when(kafka.send(eq("t.confirmed"), eq("42"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.onBookingEvent(event(BookingEvent.Type.CONFIRMED, null));

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(eq("t.confirmed"), eq("42"), payload.capture());
        assertThat(payload.getValue()).contains("\"eventType\":\"BookingConfirmed\"");
    }

    @Test
    void bookingCancelledCarriesTheReason() {
        when(kafka.send(eq("t.cancelled"), eq("42"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.onBookingEvent(event(BookingEvent.Type.CANCELLED, "PAYMENT_FAILED"));

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(eq("t.cancelled"), eq("42"), payload.capture());
        assertThat(payload.getValue())
                .contains("\"eventType\":\"BookingCancelled\"")
                .contains("\"reason\":\"PAYMENT_FAILED\"");
    }

    @Test
    void aKafkaFailureNeverPropagates() {
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenThrow(new RuntimeException("kafka down"));

        assertThatCode(() -> publisher.onBookingEvent(event(BookingEvent.Type.CONFIRMED, null)))
                .doesNotThrowAnyException();
    }
}