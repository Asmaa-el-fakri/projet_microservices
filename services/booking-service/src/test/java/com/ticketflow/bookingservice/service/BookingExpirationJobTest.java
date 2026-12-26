package com.ticketflow.bookingservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.repos.BookingRepo;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class BookingExpirationJobTest {

    @Mock
    BookingRepo repo;

    @Mock
    BookingExpirer expirer;

    BookingExpirationJob job;

    @BeforeEach
    void setUp() {
        job = new BookingExpirationJob(repo, expirer, Duration.ofMinutes(15));
    }

    private static Booking bookingWithId(long id) {
        Booking b = new Booking("user-1", 2L, 1);
        ReflectionTestUtils.setField(b, "id", id);
        return b;
    }

    @Test
    void looksForPendingBookingsOlderThanTheHoldDuration() {
        when(repo.findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                eq(BookingStatus.PENDING_PAYMENT), any(Instant.class))).thenReturn(List.of());
        Instant before = Instant.now();

        job.expireOverdueBookings();

        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(repo).findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                eq(BookingStatus.PENDING_PAYMENT), cutoff.capture());
        assertThat(cutoff.getValue()).isBetween(
                before.minus(Duration.ofMinutes(15)).minusSeconds(1),
                Instant.now().minus(Duration.ofMinutes(15)).plusSeconds(1));
    }

    @Test
    void aFailureOnOneBookingDoesNotStopTheOthers() {
        when(repo.findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(any(), any(Instant.class)))
                .thenReturn(List.of(bookingWithId(1L), bookingWithId(2L)));
        when(expirer.expire(1L)).thenThrow(new RuntimeException("conflit"));
        when(expirer.expire(2L)).thenReturn(true);

        job.expireOverdueBookings();

        verify(expirer).expire(2L);
    }
}