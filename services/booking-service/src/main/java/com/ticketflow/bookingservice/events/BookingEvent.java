package com.ticketflow.bookingservice.events;

import com.ticketflow.bookingservice.entities.Booking;
import java.math.BigDecimal;

// Evenement interne de booking-service. BookingEventPublisher le transforme
// en message Kafka apres le commit (voir docs/EVENTS.md).
public record BookingEvent(
        Type type,
        Long bookingId,
        Long catalogEventId,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal totalPrice,
        String customerRef,
        String reason) {

    public enum Type {
        CREATED, CONFIRMED, CANCELLED
    }

    public static BookingEvent of(Type type, Booking b, String reason) {
        return new BookingEvent(type, b.getId(), b.getEventId(), b.getQuantity(),
                b.getUnitPrice(), b.getTotalPrice(), b.getOwnerId(), reason);
    }
}