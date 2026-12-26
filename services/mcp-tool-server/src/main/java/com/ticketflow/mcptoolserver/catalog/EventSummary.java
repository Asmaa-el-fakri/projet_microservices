package com.ticketflow.mcptoolserver.catalog;

import java.math.BigDecimal;

// Seuls les champs publics d'un événement publié.
public record EventSummary(
        Long id,
        String title,
        String summary,
        String eventDate,
        String city,
        String venue,
        String category,
        BigDecimal price,
        int capacity) {
}