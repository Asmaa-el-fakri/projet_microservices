package com.ticketflow.notificationservice.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class NotificationTemplatesTest {

    @Test
    void aConfirmedBookingMentionsItsNumberAndPlaces() {
        Optional<NotificationTemplates.Content> c = NotificationTemplates.render("BookingConfirmed",
                Map.of("bookingId", 7, "quantity", 2, "customerRef", "user-1"));

        assertThat(c).isPresent();
        assertThat(c.get().title()).isEqualTo("Réservation confirmée");
        assertThat(c.get().message()).contains("n° 7").contains("2 place(s)");
    }

    @Test
    void anExpiredBookingExplainsWhy() {
        Optional<NotificationTemplates.Content> c = NotificationTemplates.render("BookingCancelled",
                Map.of("bookingId", 7, "reason", "EXPIRED"));

        assertThat(c.get().message()).contains("n° 7").contains("délai de paiement");
    }

    @Test
    void aBookingCancelledByTheCustomerSaysSo() {
        Optional<NotificationTemplates.Content> c = NotificationTemplates.render("BookingCancelled",
                Map.of("bookingId", 7, "reason", "CUSTOMER"));

        assertThat(c.get().message()).contains("à ta demande");
    }

    @Test
    void aCancelledPaymentHasItsOwnTitle() {
        Optional<NotificationTemplates.Content> c = NotificationTemplates.render("PaymentFailed",
                Map.of("bookingId", 7, "reason", "CANCELLED"));

        assertThat(c.get().title()).isEqualTo("Paiement annulé");
    }

    @Test
    void theTicketNotificationNeverCarriesAVerificationCode() {
        Optional<NotificationTemplates.Content> c = NotificationTemplates.render("TicketIssued",
                Map.of("bookingId", 7, "quantity", 3, "ticketIds", java.util.List.of(1, 2, 3),
                        "verificationCode", "secret-code"));

        assertThat(c.get().message()).contains("3 billet(s)").doesNotContain("secret-code");
    }

    @Test
    void anUnknownTypeProducesNothing() {
        assertThat(NotificationTemplates.render("BookingExpired", Map.of("bookingId", 7))).isEmpty();
    }
}