package com.ticketflow.notificationservice.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Map;

// Enveloppe commune des evenements (voir docs/EVENTS.md) : seuls les champs utiles sont lus
@JsonIgnoreProperties(ignoreUnknown = true)
public record EventEnvelope(String eventId, String eventType, Map<String, Object> data) {
}