package com.ticketflow.aiassistantservice.model;

import java.util.Set;

// Liste blanche des outils que l'application accepte d'exécuter (cahier des charges, section 6.2).
public final class ToolNames {

    public static final String SEARCH = "search_public_events";
    public static final String GET = "get_public_event";
    public static final Set<String> ALLOWED = Set.of(SEARCH, GET);

    private ToolNames() {
    }
}