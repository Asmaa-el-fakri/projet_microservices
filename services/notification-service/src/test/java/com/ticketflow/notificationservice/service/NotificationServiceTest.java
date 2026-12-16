package com.ticketflow.notificationservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ticketflow.notificationservice.entities.Notification;
import com.ticketflow.notificationservice.events.EventEnvelope;
import com.ticketflow.notificationservice.repos.NotificationRepo;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    NotificationRepo repo;

    NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(repo);
    }

    private static EventEnvelope confirmed(String eventId, Object customerRef) {
        java.util.HashMap<String, Object> data = new java.util.HashMap<>();
        data.put("bookingId", 7);
        data.put("quantity", 2);
        data.put("customerRef", customerRef);
        return new EventEnvelope(eventId, "BookingConfirmed", data);
    }

    @Test
    void createsOneNotificationForTheCustomerOfTheEvent() {
        when(repo.existsByEventId("e1")).thenReturn(false);
        when(repo.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        Optional<Notification> result = service.ingest(confirmed("e1", "user-1"));

        assertThat(result).isPresent();
        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repo).save(saved.capture());
        assertThat(saved.getValue().getOwnerId()).isEqualTo("user-1");
        assertThat(saved.getValue().getEventId()).isEqualTo("e1");
        assertThat(saved.getValue().getBookingId()).isEqualTo(7L);
        assertThat(saved.getValue().getTitle()).isEqualTo("Réservation confirmée");
        assertThat(saved.getValue().isRead()).isFalse();
    }

    @Test
    void anEventAlreadyNotifiedIsIgnored() {
        when(repo.existsByEventId("e1")).thenReturn(true);

        assertThat(service.ingest(confirmed("e1", "user-1"))).isEmpty();

        verify(repo, never()).save(any());
    }

    @Test
    void aTypeWithoutNotificationIsIgnored() {
        EventEnvelope other = new EventEnvelope("e2", "BookingExpired", Map.of("bookingId", 7));

        assertThat(service.ingest(other)).isEmpty();

        verify(repo, never()).save(any());
    }

    @Test
    void aMissingCustomerRefIsInvalid() {
        assertThatThrownBy(() -> service.ingest(confirmed("e1", null)))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void aMissingEventIdIsInvalid() {
        assertThatThrownBy(() -> service.ingest(confirmed(" ", "user-1")))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void theOwnerCanMarkANotificationAsRead() {
        Notification n = new Notification("e1", "BookingConfirmed", "user-1", 7L, "t", "m");
        when(repo.findByIdAndOwnerId(5L, "user-1")).thenReturn(Optional.of(n));

        assertThat(service.markRead(5L, "user-1").isRead()).isTrue();
    }

    @Test
    void theNotificationOfAnotherCustomerAnswers404() {
        when(repo.findByIdAndOwnerId(5L, "other")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead(5L, "other"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
    }
}