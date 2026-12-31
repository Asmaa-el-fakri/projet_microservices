package com.ticketflow.notificationservice.dto;

import com.ticketflow.notificationservice.entities.Notification;
import java.time.Instant;

public record NotificationResponse(
        Long id,
        String eventType,
        Long bookingId,
        String title,
        String message,
        Instant createdAt,
        boolean read) {

    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(), n.getEventType(), n.getBookingId(), n.getTitle(),
                n.getMessage(), n.getCreatedAt(), n.isRead());
    }
}