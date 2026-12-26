package com.ticketflow.mcptoolserver.catalog;

import java.util.List;
import java.util.Optional;

// Accès en lecture au catalogue public. L'implémentation appelle event-service.
public interface EventCatalog {

    List<EventSummary> search(SearchCriteria criteria);

    // Un événement non publié est traité comme s'il n'existait pas.
    Optional<EventSummary> find(long id);
}