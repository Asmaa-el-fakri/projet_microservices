package com.ticketflow.bookingservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.events.BookingEvent;
import com.ticketflow.bookingservice.repos.BookingRepo;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class BookingCancellerTest {

    @Mock
    BookingRepo repo;

    @Mock
    SeatStockService stock;

    @Mock
    ApplicationEventPublisher events;

    BookingCanceller canceller;

    @BeforeEach
    void setUp() {
        canceller = new BookingCanceller(repo, stock, events);
    }

    private static Booking pendingBooking() {
        Booking b = new Booking("user-1", 2L, 3);
        b.applyPrice(new BigDecimal("150.00"));
        b.attachPayment(9L);
        return b;
    }

    @Test
    void cancelsAPendingBookingReleasesItsSeatsAndAnnouncesIt() {
        Booking b = pendingBooking();
        when(repo.findById(42L)).thenReturn(Optional.of(b));

        Booking result = canceller.cancelPending(42L);

        assertThat(result.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        verify(repo).save(b);
        verify(stock).release(2L, 3);
        ArgumentCaptor<BookingEvent> event = ArgumentCaptor.forClass(BookingEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().type()).isEqualTo(BookingEvent.Type.CANCELLED);
        assertThat(event.getValue().reason()).isEqualTo("CUSTOMER");
    }

    @Test
    void aBookingAlreadyFinishedIsReturnedUntouched() {
        Booking b = pendingBooking();
        b.cancel();
        when(repo.findById(42L)).thenReturn(Optional.of(b));

        Booking result = canceller.cancelPending(42L);

        assertThat(result.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        verify(repo, never()).save(any());
        verifyNoInteractions(stock, events);
    }

    @Test
    void anUnknownBookingAnswers404() {
        when(repo.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> canceller.cancelPending(7L))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));

        verifyNoInteractions(stock, events);
    }
}