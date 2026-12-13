package com.ticketflow.ticketservice.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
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
class TicketIssuedPublisherTest {

    @Mock
    KafkaTemplate<String, String> kafka;

    TicketIssuedPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new TicketIssuedPublisher(kafka, JsonMapper.builder().build(), "t.issued");
    }

    private static TicketIssuedEvent event() {
        return new TicketIssuedEvent(7L, 2L, "user-1", List.of(100L, 101L));
    }

    @Test
    void publishesTheEnvelopeOnTheTicketTopicWithTheBookingAsKey() {
        when(kafka.send(eq("t.issued"), eq("7"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.onTicketIssued(event());

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(eq("t.issued"), eq("7"), payload.capture());
        assertThat(payload.getValue())
                .contains("\"eventType\":\"TicketIssued\"")
                .contains("\"correlationId\":\"booking-7\"")
                .contains("\"bookingId\":7")
                .contains("\"quantity\":2")
                .contains("\"ticketIds\":[100,101]")
                .contains("\"customerRef\":\"user-1\"");
    }

    @Test
    void theVerificationCodeNeverTravelsInTheEvent() {
        when(kafka.send(eq("t.issued"), eq("7"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.onTicketIssued(event());

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(eq("t.issued"), eq("7"), payload.capture());
        assertThat(payload.getValue()).doesNotContain("verificationCode");
    }

    @Test
    void aKafkaFailureNeverPropagates() {
        when(kafka.send(anyString(), anyString(), anyString())).thenThrow(new RuntimeException("kafka down"));

        assertThatCode(() -> publisher.onTicketIssued(event())).doesNotThrowAnyException();
    }
}