package com.ticketflow.aiassistantservice.llm;

import java.util.List;
import java.util.Map;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

public class RestBookingsClient implements BookingsClient {

    private final RestClient client;

    public RestBookingsClient(RestClient client) {
        this.client = client;
    }

    @Override
    public List<Map<String, Object>> mine(String bearerToken) {
        List<Map<String, Object>> body = client.get()
                .uri("/api/bookings")
                .header("Authorization", "Bearer " + bearerToken)
                .retrieve()
                .body(new ParameterizedTypeReference<List<Map<String, Object>>>() {
                });
        return body == null ? List.of() : body;
    }
}