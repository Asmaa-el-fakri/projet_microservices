package com.ticketflow.mcptoolserver.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class RestEventCatalogTest {

    private static final String PAGE = """
            {"content":[
              {"id":2,"title":"Festival Jazz","summary":"Soiree jazz","eventDate":"2027-07-01T19:00:00Z",
               "city":"Casablanca","venue":"Theatre","category":"Musique","price":150.00,"capacity":500,
               "status":"PUBLISHED","organizerId":"secret-sub"},
              {"id":9,"title":"Brouillon","summary":"x","eventDate":"2027-08-01T19:00:00Z",
               "city":"Rabat","venue":"v","category":"c","price":10,"capacity":5,"status":"DRAFT"}
            ],"page":{"size":5,"number":0,"totalElements":2,"totalPages":1}}
            """;

    private static final String EVENT = """
            {"id":2,"title":"Festival Jazz","summary":"Soiree jazz","eventDate":"2027-07-01T19:00:00Z",
             "city":"Casablanca","venue":"Theatre","category":"Musique","price":150.00,"capacity":500,
             "status":"PUBLISHED"}
            """;

    MockRestServiceServer server;
    RestEventCatalog catalog;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://event-service");
        server = MockRestServiceServer.bindTo(builder).build();
        catalog = new RestEventCatalog(builder.build());
    }

    private static SearchCriteria criteria(String q, int limit) {
        return new SearchCriteria(q, "Casablanca", null, LocalDate.of(2027, 7, 1), null,
                null, new BigDecimal("200"), limit);
    }

    @Test
    void searchKeepsOnlyPublishedEvents() {
        server.expect(requestTo(containsString("/api/events")))
                .andRespond(withSuccess(PAGE, MediaType.APPLICATION_JSON));

        List<EventSummary> result = catalog.search(criteria("jazz", 5));

        assertThat(result).extracting(EventSummary::title).containsExactly("Festival Jazz");
        server.verify();
    }

    @Test
    void searchSendsTheCriteriaAndTheLimit() {
        server.expect(requestTo(allOf(containsString("size=3"), containsString("q=jazz"),
                        containsString("city=Casablanca"), containsString("dateFrom=2027-07-01"),
                        containsString("maxPrice=200"))))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(PAGE, MediaType.APPLICATION_JSON));

        catalog.search(criteria("jazz", 3));

        server.verify();
    }

    @Test
    void findReturnsAPublishedEvent() {
        server.expect(requestTo("http://event-service/api/events/2"))
                .andRespond(withSuccess(EVENT, MediaType.APPLICATION_JSON));

        Optional<EventSummary> e = catalog.find(2);

        assertThat(e).isPresent();
        assertThat(e.get().capacity()).isEqualTo(500);
    }

    @Test
    void findAnUnknownEventIsEmpty() {
        server.expect(requestTo("http://event-service/api/events/99"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(catalog.find(99)).isEmpty();
    }

    @Test
    void findADraftIsHiddenAsIfItDidNotExist() {
        server.expect(requestTo("http://event-service/api/events/9"))
                .andRespond(withSuccess(EVENT.replace("PUBLISHED", "DRAFT"), MediaType.APPLICATION_JSON));

        assertThat(catalog.find(9)).isEmpty();
    }

    @Test
    void aServerErrorIsReportedAsUnavailable() {
        server.expect(requestTo(containsString("/api/events")))
                .andRespond(withServerError());

        assertThatThrownBy(() -> catalog.search(criteria(null, 5)))
                .isInstanceOf(CatalogUnavailableException.class);
    }
}