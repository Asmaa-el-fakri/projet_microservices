package com.ticketflow.bookingservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.bookingservice.clients.EventClient;
import com.ticketflow.bookingservice.clients.EventView;
import com.ticketflow.bookingservice.clients.PaymentClient;
import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.repos.BookingRepo;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class BookingCancellationServiceTest {

    @Mock
    BookingRepo repo;

    @Mock
    PaymentClient paymentClient;

    @Mock
    BookingCanceller canceller;

    @Mock
    EventClient eventClient;

    BookingCancellationService service;

    private final Jwt jwt = Jwt.withTokenValue("tok").header("alg", "none").subject("user-1").build();

    @BeforeEach
    void setUp() {
        service = new BookingCancellationService(repo, paymentClient, canceller, eventClient, Duration.ofHours(48));
    }

    private static Booking pendingBooking(Long paymentId) {
        Booking b = new Booking("user-1", 2L, 3);
        ReflectionTestUtils.setField(b, "id", 42L);
        b.applyPrice(new BigDecimal("150.00"));
        if (paymentId != null) {
            b.attachPayment(paymentId);
        }
        return b;
    }

    private static Booking confirmedBooking() {
        Booking b = pendingBooking(9L);
        b.confirm();
        return b;
    }

    private static EventView event(Instant date) {
        return new EventView(2L, "Concert Rock", "Resume", date, "Paris", "Stade", "Musique",
                new BigDecimal("150.00"), 500, "PUBLISHED");
    }

    private static Request request() {
        return Request.create(Request.HttpMethod.POST, "/x", Map.of(),
                new byte[0], StandardCharsets.UTF_8, new RequestTemplate());
    }

    @Test
    void cancelsThePaymentFirstThenTheBooking() {
        Booking b = pendingBooking(9L);
        when(repo.findByIdAndOwnerId(42L, "user-1")).thenReturn(Optional.of(b));
        when(canceller.cancelPending(42L)).thenReturn(b);

        Booking result = service.cancel(42L, jwt);

        assertThat(result).isSameAs(b);
        InOrder order = inOrder(paymentClient, canceller);
        order.verify(paymentClient).cancel("Bearer tok", 9L);
        order.verify(canceller).cancelPending(42L);
        verifyNoInteractions(eventClient);
    }

    @Test
    void aBookingWithoutPaymentIsCancelledWithoutCallingPaymentService() {
        Booking b = pendingBooking(null);
        when(repo.findByIdAndOwnerId(42L, "user-1")).thenReturn(Optional.of(b));
        when(canceller.cancelPending(42L)).thenReturn(b);

        service.cancel(42L, jwt);

        verifyNoInteractions(paymentClient);
        verify(canceller).cancelPending(42L);
    }

    @Test
    void aPaymentAlreadyFinishedAnswers409AndLeavesTheBookingAlone() {
        Booking b = pendingBooking(9L);
        when(repo.findByIdAndOwnerId(42L, "user-1")).thenReturn(Optional.of(b));
        when(paymentClient.cancel(any(), any())).thenThrow(
                new FeignException.Conflict("conflict", request(), new byte[0], Map.of()));

        assertThatThrownBy(() -> service.cancel(42L, jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(409));

        verify(canceller, never()).cancelPending(any());
    }

    @Test
    void paymentServiceDownAnswers503AndLeavesTheBookingAlone() {
        Booking b = pendingBooking(9L);
        when(repo.findByIdAndOwnerId(42L, "user-1")).thenReturn(Optional.of(b));
        when(paymentClient.cancel(any(), any())).thenThrow(
                new FeignException.ServiceUnavailable("down", request(), new byte[0], Map.of()));

        assertThatThrownBy(() -> service.cancel(42L, jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(503));

        verify(canceller, never()).cancelPending(any());
    }

    @Test
    void theBookingOfAnotherCustomerAnswers404() {
        when(repo.findByIdAndOwnerId(42L, "user-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancel(42L, jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));

        verifyNoInteractions(paymentClient, canceller, eventClient);
    }

    @Test
    void aConcurrentUpdateReturnsTheCurrentBooking() {
        Booking b = pendingBooking(9L);
        when(repo.findByIdAndOwnerId(42L, "user-1")).thenReturn(Optional.of(b));
        when(canceller.cancelPending(42L)).thenThrow(
                new ObjectOptimisticLockingFailureException(Booking.class, 42L));

        Booking result = service.cancel(42L, jwt);

        assertThat(result).isSameAs(b);
    }

    @Test
    void aConfirmedBookingFarFromTheEventIsCancelled() {
        Booking b = confirmedBooking();
        when(repo.findByIdAndOwnerId(42L, "user-1")).thenReturn(Optional.of(b));
        when(eventClient.getById(2L)).thenReturn(event(Instant.now().plus(Duration.ofDays(10))));
        when(canceller.cancelConfirmed(42L)).thenReturn(b);

        Booking result = service.cancel(42L, jwt);

        assertThat(result).isSameAs(b);
        verify(canceller).cancelConfirmed(42L);
        verifyNoInteractions(paymentClient);
    }

    @Test
    void aConfirmedBookingTooCloseToTheEventAnswers409() {
        Booking b = confirmedBooking();
        when(repo.findByIdAndOwnerId(42L, "user-1")).thenReturn(Optional.of(b));
        when(eventClient.getById(2L)).thenReturn(event(Instant.now().plus(Duration.ofDays(1))));

        assertThatThrownBy(() -> service.cancel(42L, jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(409);
                    assertThat(e.getReason()).contains("48 heures");
                });

        verify(canceller, never()).cancelConfirmed(any());
    }

    @Test
    void anExpiredBookingCannotBeCancelled() {
        Booking b = pendingBooking(9L);
        b.expire();
        when(repo.findByIdAndOwnerId(42L, "user-1")).thenReturn(Optional.of(b));

        assertThatThrownBy(() -> service.cancel(42L, jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(409));

        verifyNoInteractions(paymentClient, canceller, eventClient);
    }

    @Test
    void aConfirmedBookingWhenEventServiceIsDownAnswers503() {
        Booking b = confirmedBooking();
        when(repo.findByIdAndOwnerId(42L, "user-1")).thenReturn(Optional.of(b));
        when(eventClient.getById(2L)).thenThrow(
                new FeignException.ServiceUnavailable("down", request(), new byte[0], Map.of()));

        assertThatThrownBy(() -> service.cancel(42L, jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(503));

        verify(canceller, never()).cancelConfirmed(any());
    }

    @Test
    void aConfirmedBookingWhoseEventIsGoneAnswers409() {
        Booking b = confirmedBooking();
        when(repo.findByIdAndOwnerId(42L, "user-1")).thenReturn(Optional.of(b));
        when(eventClient.getById(2L)).thenThrow(
                new FeignException.NotFound("nf", request(), new byte[0], Map.of()));

        assertThatThrownBy(() -> service.cancel(42L, jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(409));

        verify(canceller, never()).cancelConfirmed(any());
    }
}