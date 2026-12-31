package com.ticketflow.bookingservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.bookingservice.clients.EventClient;
import com.ticketflow.bookingservice.clients.EventView;
import com.ticketflow.bookingservice.clients.PaymentClient;
import com.ticketflow.bookingservice.clients.PaymentView;
import com.ticketflow.bookingservice.dto.BookingRequest;
import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.events.BookingEvent;
import com.ticketflow.bookingservice.repos.BookingRepo;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class BookingServiceEventsTest {

    @Mock
    BookingRepo repo;

    @Mock
    EventClient eventClient;

    @Mock
    PaymentClient paymentClient;
    @Mock
    SeatStockService stock;

    @Mock
    ApplicationEventPublisher events;

    BookingService service;

    private final Jwt jwt = Jwt.withTokenValue("tok").header("alg", "none").subject("user-1").build();

    @BeforeEach
    void setUp() {
        service = new BookingService(repo, eventClient, paymentClient, stock, events, "MAD");
        lenient().when(repo.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            if (b.getId() == null) {
                ReflectionTestUtils.setField(b, "id", 42L);
            }
            return b;
        });
    }

    private static EventView event(String price) {
        return new EventView(1L, "Concert Rock", "Resume", Instant.parse("2027-06-15T20:00:00Z"),
                "Paris", "Stade", "Musique", new BigDecimal(price), 500, "PUBLISHED");
    }

    @Test
    void aPaidBookingAnnouncesBookingCreated() {
        when(eventClient.getById(1L)).thenReturn(event("150.00"));
        when(paymentClient.create(any(), any()))
                .thenReturn(new PaymentView(9L, 42L, new BigDecimal("300.00"), "MAD", "PENDING"));

        service.create(new BookingRequest(1L, 2), jwt);

        ArgumentCaptor<BookingEvent> captured = ArgumentCaptor.forClass(BookingEvent.class);
        verify(events).publishEvent(captured.capture());
        assertThat(captured.getValue().type()).isEqualTo(BookingEvent.Type.CREATED);
        assertThat(captured.getValue().bookingId()).isEqualTo(42L);
        assertThat(captured.getValue().totalPrice()).isEqualByComparingTo("300.00");
    }

    @Test
    void aFreeBookingAnnouncesBookingConfirmed() {
        when(eventClient.getById(1L)).thenReturn(event("0.00"));

        service.create(new BookingRequest(1L, 2), jwt);

        ArgumentCaptor<BookingEvent> captured = ArgumentCaptor.forClass(BookingEvent.class);
        verify(events).publishEvent(captured.capture());
        assertThat(captured.getValue().type()).isEqualTo(BookingEvent.Type.CONFIRMED);
    }

    @Test
    void aFailedPaymentCreationAnnouncesNothing() {
        when(eventClient.getById(1L)).thenReturn(event("150.00"));
        Request request = Request.create(Request.HttpMethod.POST, "/x", Map.of(),
                new byte[0], StandardCharsets.UTF_8, new RequestTemplate());
        when(paymentClient.create(any(), any())).thenThrow(
                new FeignException.ServiceUnavailable("down", request, new byte[0], Map.of()));

        assertThatThrownBy(() -> service.create(new BookingRequest(1L, 1), jwt))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);

        verifyNoInteractions(events);
    }
}