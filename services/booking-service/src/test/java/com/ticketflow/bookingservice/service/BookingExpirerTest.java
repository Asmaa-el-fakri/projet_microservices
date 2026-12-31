package com.ticketflow.bookingservice.service;

import static org.assertj.core.api.Assertions.assertThat;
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

@ExtendWith(MockitoExtension.class)
class BookingExpirerTest {

    @Mock
    BookingRepo repo;

    @Mock
    SeatStockService stock;

    @Mock
    ApplicationEventPublisher events;

    BookingExpirer expirer;

    @BeforeEach
    void setUp() {
        expirer = new BookingExpirer(repo, stock, events);
    }

    private static Booking pendingBooking() {
        Booking b = new Booking("user-1", 2L, 3);
        b.applyPrice(new BigDecimal("150.00"));
        b.attachPayment(9L);
        return b;
    }

    @Test
    void expiresAPendingBookingAndReleasesItsSeats() {
        Booking b = pendingBooking();
        when(repo.findById(7L)).thenReturn(Optional.of(b));

        boolean expired = expirer.expire(7L);

        assertThat(expired).isTrue();
        assertThat(b.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        verify(repo).save(b);
        verify(stock).release(2L, 3);
        ArgumentCaptor<BookingEvent> event = ArgumentCaptor.forClass(BookingEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().type()).isEqualTo(BookingEvent.Type.CANCELLED);
        assertThat(event.getValue().reason()).isEqualTo("EXPIRED");
    }

    @Test
    void aBookingAlreadyConfirmedIsLeftAlone() {
        Booking b = pendingBooking();
        b.confirm();
        when(repo.findById(7L)).thenReturn(Optional.of(b));

        boolean expired = expirer.expire(7L);

        assertThat(expired).isFalse();
        assertThat(b.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        verify(repo, never()).save(any());
        verifyNoInteractions(stock, events);
    }

    @Test
    void anUnknownBookingIsIgnored() {
        when(repo.findById(8L)).thenReturn(Optional.empty());

        assertThat(expirer.expire(8L)).isFalse();

        verify(repo, never()).save(any());
        verifyNoInteractions(stock, events);
    }
}