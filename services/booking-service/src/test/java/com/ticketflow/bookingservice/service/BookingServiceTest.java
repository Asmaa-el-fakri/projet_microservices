package com.ticketflow.bookingservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ticketflow.bookingservice.clients.EventClient;
import com.ticketflow.bookingservice.clients.EventView;
import com.ticketflow.bookingservice.clients.PaymentClient;
import com.ticketflow.bookingservice.clients.PaymentCreateRequest;
import com.ticketflow.bookingservice.clients.PaymentView;
import com.ticketflow.bookingservice.dto.BookingRequest;
import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.repos.BookingRepo;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock
    BookingRepo repo;
    @Mock
    SeatStockService stock;
    @Mock
    EventClient eventClient;

    @Mock
    PaymentClient paymentClient;
    @Mock
    org.springframework.context.ApplicationEventPublisher events;

    BookingService service;

    private final Jwt jwt = Jwt.withTokenValue("tok").header("alg", "none").subject("user-1").build();

    @BeforeEach
    void setUp() {
        service = new BookingService(repo, eventClient, paymentClient, stock, events, "MAD");
        // save() renvoie l'entite avec un identifiant, comme la base
        lenient().when(repo.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            if (b.getId() == null) {
                ReflectionTestUtils.setField(b, "id", 42L);
            }
            return b;
        });
    }

    private static Request request() {
        return Request.create(Request.HttpMethod.GET, "/x", Map.of(),
                new byte[0], StandardCharsets.UTF_8, new RequestTemplate());
    }

    private static EventView event(String price) {
        return new EventView(1L, "Concert Rock", "Resume", Instant.parse("2027-06-15T20:00:00Z"),
                "Paris", "Stade", "Musique", new BigDecimal(price), 500, "PUBLISHED");
    }

    @Test
    void createsBookingWithFrozenPriceAndPayment() {
        when(eventClient.getById(1L)).thenReturn(event("150.00"));
        when(paymentClient.create(any(), any()))
                .thenReturn(new PaymentView(9L, 42L, new BigDecimal("300.00"), "MAD", "PENDING"));

        Booking booking = service.create(new BookingRequest(1L, 2), jwt);

        assertThat(booking.getOwnerId()).isEqualTo("user-1");
        assertThat(booking.getUnitPrice()).isEqualByComparingTo("150.00");
        assertThat(booking.getTotalPrice()).isEqualByComparingTo("300.00");
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(booking.getPaymentId()).isEqualTo(9L);

        ArgumentCaptor<PaymentCreateRequest> body = ArgumentCaptor.forClass(PaymentCreateRequest.class);
        verify(paymentClient).create(eq("Bearer tok"), body.capture());
        assertThat(body.getValue().bookingId()).isEqualTo(42L);
        assertThat(body.getValue().amount()).isEqualByComparingTo("300.00");
        assertThat(body.getValue().currency()).isEqualTo("MAD");
    }

    @Test
    void freeEventIsConfirmedWithoutPayment() {
        when(eventClient.getById(1L)).thenReturn(event("0.00"));

        Booking booking = service.create(new BookingRequest(1L, 2), jwt);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getPaymentId()).isNull();
        verify(paymentClient, never()).create(any(), any());
    }

    @Test
    void returns404WhenEventIsUnknown() {
        when(eventClient.getById(999L)).thenThrow(
                new FeignException.NotFound("not found", request(), new byte[0], Map.of()));

        assertThatThrownBy(() -> service.create(new BookingRequest(999L, 1), jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
        verify(repo, never()).save(any());
        verify(paymentClient, never()).create(any(), any());
    }

    @Test
    void returns503WhenEventServiceFails() {
        when(eventClient.getById(1L)).thenThrow(
                new FeignException.ServiceUnavailable("down", request(), new byte[0], Map.of()));

        assertThatThrownBy(() -> service.create(new BookingRequest(1L, 1), jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(503));
        verify(repo, never()).save(any());
    }

    @Test
    void cancelsBookingAndReturns503WhenPaymentServiceFails() {
        when(eventClient.getById(1L)).thenReturn(event("150.00"));
        when(paymentClient.create(any(), any())).thenThrow(
                new FeignException.ServiceUnavailable("down", request(), new byte[0], Map.of()));

        assertThatThrownBy(() -> service.create(new BookingRequest(1L, 1), jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(503));

        ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
        verify(repo, atLeastOnce()).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void returns409WhenPaymentAlreadyExists() {
        when(eventClient.getById(1L)).thenReturn(event("150.00"));
        when(paymentClient.create(any(), any())).thenThrow(
                new FeignException.Conflict("conflict", request(), new byte[0], Map.of()));

        assertThatThrownBy(() -> service.create(new BookingRequest(1L, 1), jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(409));
    }

    @Test
    void returns503WhenPaymentCircuitIsOpen() {
        CircuitBreaker cb = CircuitBreaker.ofDefaults("PaymentClient");
        cb.transitionToOpenState();
        when(eventClient.getById(1L)).thenReturn(event("150.00"));
        when(paymentClient.create(any(), any())).thenThrow(
                new RuntimeException("wrapped", CallNotPermittedException.createCallNotPermittedException(cb)));

        assertThatThrownBy(() -> service.create(new BookingRequest(1L, 1), jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(503));
    }

    @Test
    void aClientCannotReadSomeoneElsesBooking() {
        when(repo.findByIdAndOwnerId(1L, "other")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(1L, "other"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
    }
}