package com.ticketflow.mcptoolserver.catalog;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

// Appelle l'API publique d'event-service (GET /api/events). Aucun jeton : ces routes sont publiques.
public class RestEventCatalog implements EventCatalog {

    private static final String PUBLISHED = "PUBLISHED";

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EventDto(Long id, String title, String summary, String eventDate, String city, String venue,
                           String category, BigDecimal price, Integer capacity, String status) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EventPage(List<EventDto> content) {
    }

    private final RestClient client;

    public RestEventCatalog(RestClient client) {
        this.client = client;
    }

    @Override
    public List<EventSummary> search(SearchCriteria c) {
        try {
            EventPage page = client.get()
                    .uri(uri -> {
                        UriBuilder b = uri.path("/api/events")
                                .queryParam("sort", "eventDate")
                                .queryParam("direction", "asc")
                                .queryParam("page", 0)
                                .queryParam("size", c.limit());
                        Map<String, Object> vars = new HashMap<>();
                        add(b, vars, "q", c.q());
                        add(b, vars, "city", c.city());
                        add(b, vars, "category", c.category());
                        add(b, vars, "dateFrom", c.dateFrom());
                        add(b, vars, "dateTo", c.dateTo());
                        add(b, vars, "minPrice", c.minPrice());
                        add(b, vars, "maxPrice", c.maxPrice());
                        return b.build(vars);
                    })
                    .retrieve()
                    .body(EventPage.class);
            if (page == null || page.content() == null) {
                return List.of();
            }
            // Défense en profondeur : même si event-service renvoyait autre chose, seuls les publiés sortent.
            return page.content().stream()
                    .filter(e -> PUBLISHED.equals(e.status()))
                    .map(RestEventCatalog::toSummary)
                    .toList();
        } catch (RestClientException e) {
            throw new CatalogUnavailableException(e);
        }
    }

    @Override
    public Optional<EventSummary> find(long id) {
        try {
            EventDto dto = client.get().uri("/api/events/{id}", id).retrieve().body(EventDto.class);
            if (dto == null || !PUBLISHED.equals(dto.status())) {
                return Optional.empty();
            }
            return Optional.of(toSummary(dto));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw new CatalogUnavailableException(e);
        }
    }

    // Les valeurs passent par des variables d'URI : elles sont encodées, jamais interprétées.
    private static void add(UriBuilder b, Map<String, Object> vars, String name, Object value) {
        if (value != null) {
            b.queryParam(name, "{" + name + "}");
            vars.put(name, value.toString());
        }
    }

    private static EventSummary toSummary(EventDto e) {
        return new EventSummary(e.id(), e.title(), e.summary(), e.eventDate(), e.city(), e.venue(),
                e.category(), e.price(), e.capacity() == null ? 0 : e.capacity());
    }
}