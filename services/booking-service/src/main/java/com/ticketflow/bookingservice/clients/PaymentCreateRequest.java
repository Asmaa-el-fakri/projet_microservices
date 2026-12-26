package com.ticketflow.bookingservice.clients;

import java.math.BigDecimal;

public record PaymentCreateRequest(Long bookingId, BigDecimal amount, String currency) {
}