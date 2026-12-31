package com.ticketflow.mcptoolserver.catalog;

import java.math.BigDecimal;
import java.time.LocalDate;

// Critères déjà validés par le serveur MCP : tout champ absent vaut null.
public record SearchCriteria(
        String q,
        String city,
        String category,
        LocalDate dateFrom,
        LocalDate dateTo,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        int limit) {
}