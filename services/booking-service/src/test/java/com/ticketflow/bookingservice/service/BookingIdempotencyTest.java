package com.ticketflow.bookingservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.bookingservice.clients.EventClient;
import com.ticketflow.bookingservice.clients.EventView;
import com.ticketflow.bookingservice.clients.PaymentClient;
import com.ticketflow.bookingservice.dto.BookingRequest;
import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.repos.BookingRepo;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class BookingIdempotencyTest {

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
    }

    private void saveAssignsAnId() {
        lenient().when(repo.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            if (b.getId() == null) {
                ReflectionTestUtils.setField(b, "id", 42L);
            }
            return b;
        });
    }

    private static Booking existingBooking() {
        Booking b = new Booking("user-1", 1L, 2);
        ReflectionTestUtils.setField(b, "id", 42L);
        b.applyPrice(new BigDecimal("150.00"));
        return b;
    }

    private static EventView event(String price) {
        return new EventView(1L, "Concert Rock", "Resume", Instant.parse("2027-06-15T20:00:00Z"),
                "Paris", "Stade", "Musique", new BigDecimal(price), 500, "PUBLISHED");
    }

    private static Request request() {
        return Request.create(Request.HttpMethod.POST, "/x", Map.of(),
                new byte[0], StandardCharsets.UTF_8, new RequestTemplate());
    }

    @Test
    void theSameKeyAndTheSameRequestReturnTheExistingBooking() {
        when(repo.findByOwnerIdAndIdempotencyKey("user-1", "key-1")).thenReturn(Optional.of(existingBooking()));

        Booking result = service.create(new BookingRequest(1L, 2), jwt, "key-1");

        assertThat(result.getId()).isEqualTo(42L);
        verify(repo, never()).save(any());
        verifyNoInteractions(eventClient, paymentClient, stock, events);
    }

    @Test
    void theSameKeyWithAnotherRequestAnswers409() {
        when(repo.findByOwnerIdAndIdempotencyKey("user-1", "key-1")).thenReturn(Optional.of(existingBooking()));

        assertThatThrownBy(() -> service.create(new BookingRequest(1L, 3), jwt, "key-1"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(409));

        verifyNoInteractions(eventClient, stock, events);
    }

    @Test
    void aNewKeyIsStoredOnTheBooking() {
        saveAssignsAnId();
        when(repo.findByOwnerIdAndIdempotencyKey("user-1", "key-1")).thenReturn(Optional.empty());
        when(eventClient.getById(1L)).thenReturn(event("0.00"));

        service.create(new BookingRequest(1L, 2), jwt, "key-1");

        ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
        verify(repo, atLeastOnce()).save(saved.capture());
        assertThat(saved.getValue().getIdempotencyKey()).isEqualTo("key-1");
    }

    @Test
    void twoSimultaneousRequestsWithTheSameKeyCreateOneBooking() {
        Booking winner = existingBooking();
        when(repo.findByOwnerIdAndIdempotencyKey("user-1", "key-1"))
                .thenReturn(Optional.empty(), Optional.of(winner));
        when(eventClient.getById(1L)).thenReturn(event("150.00"));
        when(repo.save(any(Booking.class))).thenThrow(new DataIntegrityViolationException("duplicate key"));

        Booking result = service.create(new BookingRequest(1L, 2), jwt, "key-1");

        assertThat(result).isSameAs(winner);
        verify(stock).release(1L, 2);
        verify(paymentClient, never()).create(any(), any());
    }

    @Test
    void aFailedCreationReleasesTheKeySoTheClientCanRetry() {
        saveAssignsAnId();
        when(repo.findByOwnerIdAndIdempotencyKey("user-1", "key-1")).thenReturn(Optional.empty());
        when(eventClient.getById(1L)).thenReturn(event("150.00"));
        when(paymentClient.create(any(), any())).thenThrow(
                new FeignException.ServiceUnavailable("down", request(), new byte[0], Map.of()));

        assertThatThrownBy(() -> service.create(new BookingRequest(1L, 2), jwt, "key-1"))
                .isInstanceOf(ResponseStatusException.class);

        ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
        verify(repo, atLeastOnce()).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(saved.getValue().getIdempotencyKey()).isNull();
    }

    @Test
    void aTooLongKeyIsRejectedWith400() {
        String tooLong = "x".repeat(101);

        assertThatThrownBy(() -> service.create(new BookingRequest(1L, 2), jwt, tooLong))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(400));

        verifyNoInteractions(repo, eventClient, stock);
    }
}