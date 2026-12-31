package com.ticketflow.ticketservice.events;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ticketflow.ticketservice.service.TicketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class BookingCancelledListenerTest {

    private static final String CANCELLED = """
            {"eventId":"e1","eventType":"BookingCancelled","version":1,"occurredAt":"2026-12-27T10:00:00Z",\
            "aggregateId":"7","correlationId":"booking-7",\
            "data":{"bookingId":7,"reason":"CUSTOMER","customerRef":"user-1"}}
            """;

    @Mock
    TicketService tickets;

    BookingCancelledListener listener;

    @BeforeEach
    void setUp() {
        listener = new BookingCancelledListener(JsonMapper.builder().build(), tickets);
    }

    @Test
    void aCancelledBookingCancelsItsTickets() {
        listener.onMessage(CANCELLED);

        verify(tickets).cancelForBooking(7L);
    }

    @Test
    void anotherEventTypeIsIgnored() {
        listener.onMessage(CANCELLED.replace("BookingCancelled", "BookingConfirmed"));

        verify(tickets, never()).cancelForBooking(any());
    }

    @Test
    void anUnreadableMessageIsIgnored() {
        listener.onMessage("pas du json");

        verify(tickets, never()).cancelForBooking(any());
    }

    @Test
    void aMessageWithoutBookingIdIsIgnored() {
        listener.onMessage(CANCELLED.replace("\"bookingId\":7,", ""));

        verify(tickets, never()).cancelForBooking(any());
    }
}