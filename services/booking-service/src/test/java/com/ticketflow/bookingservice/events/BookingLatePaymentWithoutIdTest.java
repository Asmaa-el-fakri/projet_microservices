package com.ticketflow.bookingservice.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.repos.BookingRepo;
import com.ticketflow.bookingservice.service.SeatStockService;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class BookingLatePaymentWithoutIdTest {

    @Mock
    BookingRepo repo;

    @Mock
    SeatStockService stock;

    @Mock
    ApplicationEventPublisher events;

    @Test
    void aPaymentSucceededForAnExpiredBookingWithoutRecordedPaymentIsRefunded() {
        Booking b = new Booking("user-1", 2L, 1);
        ReflectionTestUtils.setField(b, "id", 3L);
        b.applyPrice(new BigDecimal("150.00"));
        b.expire();
        when(repo.findById(3L)).thenReturn(Optional.of(b));

        new BookingPaymentHandler(repo, stock, events).applyPaymentResult(3L, 9L, true);

        ArgumentCaptor<RefundRequest> request = ArgumentCaptor.forClass(RefundRequest.class);
        verify(events).publishEvent(request.capture());
        assertThat(request.getValue()).isEqualTo(new RefundRequest(3L, 9L, "user-1", "LATE_PAYMENT"));
    }
}