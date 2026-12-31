package com.ticketflow.bookingservice.events;

// Demande interne de remboursement : RefundRequestPublisher la transforme en message Kafka apres le commit.
// reason : CUSTOMER (annulation par le client) ou LATE_PAYMENT (paiement arrive apres l'expiration).
public record RefundRequest(Long bookingId, Long paymentId, String customerRef, String reason) {
}