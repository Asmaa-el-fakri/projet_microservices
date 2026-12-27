package com.ticketflow.notificationservice.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PaymentRefundedTemplateTest {

    @Test
    void aRefundMentionsTheAmountAndTheBooking() {
        Optional<NotificationTemplates.Content> c = NotificationTemplates.render("PaymentRefunded",
                Map.of("bookingId", 7, "amount", new BigDecimal("150.00"), "currency", "MAD",
                        "customerRef", "user-1"));

        assertThat(c).isPresent();
        assertThat(c.get().title()).isEqualTo("Remboursement effectué");
        assertThat(c.get().message()).contains("150 MAD").contains("n° 7").contains("remboursé");
    }

    @Test
    void aRefundNeverCarriesAnEmailOrAVerificationCode() {
        Optional<NotificationTemplates.Content> c = NotificationTemplates.render("PaymentRefunded",
                Map.of("bookingId", 7, "amount", 150, "currency", "MAD", "verificationCode", "secret-code"));

        assertThat(c.get().message()).doesNotContain("secret-code").doesNotContain("@");
    }
}