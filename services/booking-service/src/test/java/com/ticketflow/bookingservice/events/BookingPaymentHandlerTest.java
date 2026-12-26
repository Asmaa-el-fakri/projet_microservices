package com.ticketflow.bookingservice.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.repos.BookingRepo;
import com.ticketflow.bookingservice.service.SeatStockService;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class BookingPaymentHandlerTest {

    @Mock
    BookingRepo repo;

    @Mock
    SeatStockService stock;

    @Mock
    ApplicationEventPublisher events;

    BookingPaymentHandler handler;

    @BeforeEach
    void setUp() {
        handler = new BookingPaymentHandler(repo, stock, events);
    }

    private static Booking pendingBooking() {
        Booking b = new Booking("user-1", 2L, 1);
        b.applyPrice(new BigDecimal("150.00"));
        b.attachPayment(9L);
        return b;
    }

    @Test
    void successConfirmsThePendingBooking() {
        Booking b = pendingBooking();
        when(repo.findById(3L)).thenReturn(Optional.of(b));

        handler.applyPaymentResult(3L, 9L, true);

        assertThat(b.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        verify(repo).save(b);
        verifyNoInteractions(stock);
        ArgumentCaptor<BookingEvent> event = ArgumentCaptor.forClass(BookingEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().type()).isEqualTo(BookingEvent.Type.CONFIRMED);
        assertThat(event.getValue().customerRef()).isEqualTo("user-1");
    }

    @Test
    void failureCancelsTheBookingAndReleasesItsSeats() {
        Booking b = pendingBooking();
        when(repo.findById(3L)).thenReturn(Optional.of(b));

        handler.applyPaymentResult(3L, 9L, false);

        assertThat(b.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        verify(repo).save(b);
        verify(stock).release(2L, 1);
        ArgumentCaptor<BookingEvent> event = ArgumentCaptor.forClass(BookingEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().type()).isEqualTo(BookingEvent.Type.CANCELLED);
        assertThat(event.getValue().reason()).isEqualTo("PAYMENT_FAILED");
    }

    @Test
    void aSecondMessageChangesNothing() {
        Booking b = pendingBooking();
        b.confirm();
        when(repo.findById(3L)).thenReturn(Optional.of(b));

        handler.applyPaymentResult(3L, 9L, false);

        assertThat(b.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        verify(repo, never()).save(any());
        verifyNoInteractions(stock);
        verifyNoInteractions(events);
    }

    @Test
    void aPaymentOfAnotherBookingIsIgnored() {
        Booking b = pendingBooking();
        when(repo.findById(3L)).thenReturn(Optional.of(b));

        handler.applyPaymentResult(3L, 77L, true);

        assertThat(b.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        verify(repo, never()).save(any());
        verifyNoInteractions(stock);
        verifyNoInteractions(events);
    }

    @Test
    void anUnknownBookingIsIgnored() {
        when(repo.findById(5L)).thenReturn(Optional.empty());

        handler.applyPaymentResult(5L, 9L, true);

        verify(repo, never()).save(any());
        verifyNoInteractions(stock);
        verifyNoInteractions(events);
    }
}