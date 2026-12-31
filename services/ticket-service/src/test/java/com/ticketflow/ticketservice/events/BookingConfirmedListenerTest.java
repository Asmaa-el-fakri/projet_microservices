package com.ticketflow.ticketservice.events;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ticketflow.ticketservice.service.TicketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class BookingConfirmedListenerTest {

    private static final String CONFIRMED = """
            {"eventId":"e1","eventType":"BookingConfirmed","version":1,"occurredAt":"2026-12-08T19:51:29.088479600Z",\
            "aggregateId":"7","correlationId":"booking-7",\
            "data":{"bookingId":7,"catalogEventId":2,"quantity":3,"customerRef":"user-1"}}
            """;

    @Mock
    TicketService tickets;

    BookingConfirmedListener listener;

    @BeforeEach
    void setUp() {
        listener = new BookingConfirmedListener(JsonMapper.builder().build(), tickets);
    }

    @Test
    void aBookingConfirmedMessageIssuesTheTickets() {
        listener.onMessage(CONFIRMED);

        verify(tickets).issueForBooking(7L, 2L, 3, "user-1");
    }

    @Test
    void anotherEventTypeIsIgnored() {
        listener.onMessage(CONFIRMED.replace("BookingConfirmed", "BookingCancelled"));

        verify(tickets, never()).issueForBooking(anyLong(), anyLong(), anyInt(), anyString());
    }

    @Test
    void anUnreadableMessageIsIgnored() {
        listener.onMessage("pas du json");

        verify(tickets, never()).issueForBooking(any(), any(), anyInt(), any());
    }

    @Test
    void aConcurrentDuplicateDoesNotFail() {
        when(tickets.issueForBooking(7L, 2L, 3, "user-1"))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertThatCode(() -> listener.onMessage(CONFIRMED)).doesNotThrowAnyException();
    }
}