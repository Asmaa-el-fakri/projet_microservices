package com.ticketflow.notificationservice.events;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.notificationservice.service.InvalidEventException;
import com.ticketflow.notificationservice.service.NotificationService;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class NotificationListenerTest {

    private static final String VALID = """
            {"eventId":"e1","eventType":"BookingConfirmed","version":1,"occurredAt":"2026-12-08T19:51:29Z",\
            "aggregateId":"7","correlationId":"booking-7",\
            "data":{"bookingId":7,"catalogEventId":2,"quantity":2,"customerRef":"user-1"}}
            """;

    @Mock
    NotificationService service;

    @Mock
    KafkaTemplate<String, String> kafka;

    NotificationListener listener;

    @BeforeEach
    void setUp() {
        listener = new NotificationListener(JsonMapper.builder().build(), service, kafka, "t.dlt");
    }

    private static ConsumerRecord<String, String> record(String payload) {
        return new ConsumerRecord<>("ticketflow.booking.confirmed", 0, 0L, "7", payload);
    }

    @Test
    void aValidMessageIsIngested() {
        listener.onMessage(record(VALID));

        verify(service).ingest(any(EventEnvelope.class));
        verifyNoInteractions(kafka);
    }

    @Test
    void anUnreadableMessageGoesToTheDeadLetterTopic() {
        when(kafka.send(eq("t.dlt"), eq("7"), eq("pas du json")))
                .thenReturn(CompletableFuture.completedFuture(null));

        listener.onMessage(record("pas du json"));

        verify(kafka).send("t.dlt", "7", "pas du json");
        verify(service, never()).ingest(any());
    }

    @Test
    void anInvalidEventGoesToTheDeadLetterTopic() {
        when(service.ingest(any())).thenThrow(new InvalidEventException("customerRef manquant"));
        when(kafka.send(eq("t.dlt"), eq("7"), eq(VALID))).thenReturn(CompletableFuture.completedFuture(null));

        listener.onMessage(record(VALID));

        verify(kafka).send("t.dlt", "7", VALID);
    }

    @Test
    void aConcurrentDuplicateDoesNotFail() {
        when(service.ingest(any())).thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertThatCode(() -> listener.onMessage(record(VALID))).doesNotThrowAnyException();

        verifyNoInteractions(kafka);
    }
}