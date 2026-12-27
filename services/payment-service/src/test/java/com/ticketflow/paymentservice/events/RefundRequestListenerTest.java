package com.ticketflow.paymentservice.events;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ticketflow.paymentservice.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class RefundRequestListenerTest {

    private static final String REQUEST = """
            {"eventId":"e1","eventType":"RefundRequested","version":1,"occurredAt":"2026-12-27T10:00:00Z",\
            "aggregateId":"9","correlationId":"booking-7",\
            "data":{"bookingId":7,"paymentId":9,"customerRef":"user-1","reason":"CUSTOMER"}}
            """;

    @Mock
    PaymentService payments;

    RefundRequestListener listener;

    @BeforeEach
    void setUp() {
        listener = new RefundRequestListener(JsonMapper.builder().build(), payments);
    }

    @Test
    void aRefundRequestIsPassedToThePaymentService() {
        listener.onMessage(REQUEST);

        verify(payments).refundForBooking(9L, 7L, "user-1");
    }

    @Test
    void anotherEventTypeIsIgnored() {
        listener.onMessage(REQUEST.replace("RefundRequested", "BookingCancelled"));

        verify(payments, never()).refundForBooking(anyLong(), anyLong(), anyString());
    }

    @Test
    void anUnreadableMessageIsIgnored() {
        listener.onMessage("pas du json");

        verify(payments, never()).refundForBooking(any(), any(), any());
    }

    @Test
    void aMessageWithoutPaymentIdIsIgnored() {
        listener.onMessage(REQUEST.replace("\"paymentId\":9,", ""));

        verify(payments, never()).refundForBooking(any(), any(), any());
    }
}