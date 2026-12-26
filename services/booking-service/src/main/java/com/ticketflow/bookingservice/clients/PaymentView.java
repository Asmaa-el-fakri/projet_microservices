package com.ticketflow.bookingservice.clients;

import java.math.BigDecimal;

public record PaymentView(Long id, Long bookingId, BigDecimal amount, String currency, String status) {
}