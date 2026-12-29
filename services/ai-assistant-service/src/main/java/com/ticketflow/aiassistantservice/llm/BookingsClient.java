package com.ticketflow.aiassistantservice.llm;

import java.util.List;
import java.util.Map;

// Lecture des réservations du client, avec SON jeton : booking-service vérifie lui-même le propriétaire.
public interface BookingsClient {

    List<Map<String, Object>> mine(String bearerToken);
}