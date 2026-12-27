package com.ticketflow.bookingservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.events.BookingEvent;
import com.ticketflow.bookingservice.events.RefundRequest;
import com.ticketflow.bookingservice.repos.BookingRepo;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class BookingCancelConfirmedTest {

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

    private static Booking confirmedPaid() {
        Booking b = new Booking("user-1", 2L, 3);
        ReflectionTestUtils.setField(b, "id", 42L);
        b.applyPrice(new BigDecimal("150.00"));
        b.attachPayment(9L);
        b.confirm();
        return b;
    }

    private static Booking confirmedFree() {
        Booking b = new Booking("user-1", 2L, 2);
        ReflectionTestUtils.setField(b, "id", 43L);
        b.applyPrice(BigDecimal.ZERO);
        b.confirm();
        return b;
    }

    @Test
    void cancelsAConfirmedPaidBookingReleasesItsSeatsAndRequestsARefund() {
        Booking b = confirmedPaid();
        when(repo.findById(42L)).thenReturn(Optional.of(b));

        Booking result = canceller.cancelConfirmed(42L);

        assertThat(result.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        verify(repo).save(b);
        verify(stock).release(2L, 3);
        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events, times(2)).publishEvent(published.capture());
        List<Object> all = published.getAllValues();
        assertThat(all.get(0)).isInstanceOf(BookingEvent.class);
        assertThat(((BookingEvent) all.get(0)).type()).isEqualTo(BookingEvent.Type.CANCELLED);
        assertThat(((BookingEvent) all.get(0)).reason()).isEqualTo("CUSTOMER");
        assertThat(all.get(1)).isEqualTo(new RefundRequest(42L, 9L, "user-1", "CUSTOMER"));
    }

    @Test
    void aFreeConfirmedBookingIsCancelledWithoutRefund() {
        Booking b = confirmedFree();
        when(repo.findById(43L)).thenReturn(Optional.of(b));

        Booking result = canceller.cancelConfirmed(43L);

        assertThat(result.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        verify(stock).release(2L, 2);
        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events, times(1)).publishEvent(published.capture());
        assertThat(published.getValue()).isInstanceOf(BookingEvent.class);
    }

    @Test
    void aBookingNoLongerConfirmedIsReturnedUntouched() {
        Booking b = confirmedPaid();
        b.cancelConfirmed();
        when(repo.findById(42L)).thenReturn(Optional.of(b));

        Booking result = canceller.cancelConfirmed(42L);

        assertThat(result.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        verify(repo, never()).save(any());
        verifyNoInteractions(stock, events);
    }
}