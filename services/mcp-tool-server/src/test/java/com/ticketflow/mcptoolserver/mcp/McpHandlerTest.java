package com.ticketflow.mcptoolserver.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.mcptoolserver.catalog.CatalogUnavailableException;
import com.ticketflow.mcptoolserver.catalog.EventCatalog;
import com.ticketflow.mcptoolserver.catalog.EventSummary;
import com.ticketflow.mcptoolserver.catalog.SearchCriteria;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class McpHandlerTest {

    @Mock
    EventCatalog catalog;

    McpHandler handler;

    @BeforeEach
    void setUp() {
        handler = new McpHandler(catalog, JsonMapper.builder().build());
    }

    private static Map<String, Object> request(String method, Map<String, Object> params) {
        return Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", params);
    }

    private static Map<String, Object> call(String tool, Map<String, Object> args) {
        return request("tools/call", Map.of("name", tool, "arguments", args));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> resultOf(Optional<Map<String, Object>> response) {
        return (Map<String, Object>) response.orElseThrow().get("result");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> errorOf(Optional<Map<String, Object>> response) {
        return (Map<String, Object>) response.orElseThrow().get("error");
    }

    @SuppressWarnings("unchecked")
    private static String textOf(Map<String, Object> result) {
        return (String) ((List<Map<String, Object>>) result.get("content")).get(0).get("text");
    }

    private static EventSummary event(long id, String title) {
        return new EventSummary(id, title, "Soiree", "2027-07-01T19:00:00Z", "Casablanca", "Theatre",
                "Musique", new BigDecimal("150.00"), 500);
    }

    @Test
    void initializeEchoesASupportedProtocolVersion() {
        Map<String, Object> r = resultOf(handler.handle(
                request("initialize", Map.of("protocolVersion", "2025-03-26"))));

        assertThat(r.get("protocolVersion")).isEqualTo("2025-03-26");
        assertThat(r).containsKey("capabilities").containsKey("serverInfo");
    }

    @Test
    void initializeFallsBackToTheLatestVersion() {
        Map<String, Object> r = resultOf(handler.handle(
                request("initialize", Map.of("protocolVersion", "1999-01-01"))));

        assertThat(r.get("protocolVersion")).isEqualTo(McpHandler.LATEST_VERSION);
    }

    @Test
    void aNotificationProducesNoResponse() {
        Optional<Map<String, Object>> r = handler.handle(
                Map.of("jsonrpc", "2.0", "method", "notifications/initialized"));

        assertThat(r).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void toolsListExposesTheTwoReadOnlyTools() {
        Map<String, Object> r = resultOf(handler.handle(request("tools/list", Map.of())));

        List<Map<String, Object>> tools = (List<Map<String, Object>>) r.get("tools");
        assertThat(tools).extracting(t -> t.get("name"))
                .containsExactly("search_public_events", "get_public_event");
        assertThat(tools).allSatisfy(t -> {
            assertThat(t).containsKey("inputSchema");
            Map<String, Object> schema = (Map<String, Object>) t.get("inputSchema");
            assertThat(schema.get("additionalProperties")).isEqualTo(false);
        });
    }

    @Test
    void anUnknownMethodAnswersMethodNotFound() {
        Map<String, Object> e = errorOf(handler.handle(request("resources/list", Map.of())));

        assertThat(e.get("code")).isEqualTo(-32601);
    }

    @Test
    void anInvalidEnvelopeAnswersInvalidRequest() {
        Map<String, Object> e = errorOf(handler.handle(Map.of("id", 1, "method", "ping")));

        assertThat(e.get("code")).isEqualTo(-32600);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchReturnsABoundedListOfPublicSummaries() {
        when(catalog.search(any())).thenReturn(List.of(event(2, "Festival Jazz"), event(3, "Concert Rock")));

        Map<String, Object> r = resultOf(handler.handle(call("search_public_events", Map.of())));

        assertThat(r.get("isError")).isEqualTo(false);
        Map<String, Object> structured = (Map<String, Object>) r.get("structuredContent");
        assertThat(structured.get("count")).isEqualTo(2);
        List<Map<String, Object>> events = (List<Map<String, Object>>) structured.get("events");
        assertThat(events.get(0)).containsKeys("id", "title", "city", "price", "currency")
                .doesNotContainKeys("status", "capacity");
        assertThat(textOf(r)).contains("Festival Jazz");
    }

    @Test
    void searchPassesTheValidatedCriteriaToTheCatalog() {
        when(catalog.search(any())).thenReturn(List.of());

        handler.handle(call("search_public_events", Map.of("q", "jazz", "city", "Casablanca",
                "dateFrom", "2027-07-01", "minPrice", 10, "limit", 3)));

        ArgumentCaptor<SearchCriteria> captured = ArgumentCaptor.forClass(SearchCriteria.class);
        verify(catalog).search(captured.capture());
        SearchCriteria c = captured.getValue();
        assertThat(c.q()).isEqualTo("jazz");
        assertThat(c.city()).isEqualTo("Casablanca");
        assertThat(c.dateFrom()).isEqualTo(LocalDate.of(2027, 7, 1));
        assertThat(c.minPrice()).isEqualByComparingTo("10");
        assertThat(c.limit()).isEqualTo(3);
    }

    @Test
    void searchRejectsAnUnknownArgument() {
        Map<String, Object> r = resultOf(handler.handle(
                call("search_public_events", Map.of("customerId", 1))));

        assertThat(r.get("isError")).isEqualTo(true);
        assertThat(textOf(r)).contains("customerId");
        verifyNoInteractions(catalog);
    }

    @Test
    void searchRejectsAnInvalidDate() {
        Map<String, Object> r = resultOf(handler.handle(
                call("search_public_events", Map.of("dateFrom", "demain"))));

        assertThat(r.get("isError")).isEqualTo(true);
        verifyNoInteractions(catalog);
    }

    @Test
    void searchRejectsALimitAboveTheMaximum() {
        Map<String, Object> r = resultOf(handler.handle(
                call("search_public_events", Map.of("limit", 99))));

        assertThat(r.get("isError")).isEqualTo(true);
        verifyNoInteractions(catalog);
    }

    @Test
    void searchRejectsAMinimumPriceAboveTheMaximum() {
        Map<String, Object> r = resultOf(handler.handle(
                call("search_public_events", Map.of("minPrice", 100, "maxPrice", 50))));

        assertThat(r.get("isError")).isEqualTo(true);
        verifyNoInteractions(catalog);
    }

    @Test
    void searchRejectsCharactersThatCouldForgeAQuery() {
        Map<String, Object> r = resultOf(handler.handle(
                call("search_public_events", Map.of("q", "jazz&admin=1"))));

        assertThat(r.get("isError")).isEqualTo(true);
        verifyNoInteractions(catalog);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getReturnsThePublicDetailWithItsCapacity() {
        when(catalog.find(2L)).thenReturn(Optional.of(event(2, "Festival Jazz")));

        Map<String, Object> r = resultOf(handler.handle(call("get_public_event", Map.of("id", 2))));

        Map<String, Object> structured = (Map<String, Object>) r.get("structuredContent");
        assertThat(structured.get("id")).isEqualTo(2L);
        assertThat(structured.get("capacity")).isEqualTo(500);
    }

    @Test
    void getAnUnknownEventIsAToolError() {
        when(catalog.find(99L)).thenReturn(Optional.empty());

        Map<String, Object> r = resultOf(handler.handle(call("get_public_event", Map.of("id", 99))));

        assertThat(r.get("isError")).isEqualTo(true);
        assertThat(textOf(r)).contains("introuvable");
    }

    @Test
    void getRejectsAnInvalidId() {
        Map<String, Object> r = resultOf(handler.handle(call("get_public_event", Map.of("id", "deux"))));

        assertThat(r.get("isError")).isEqualTo(true);
        verifyNoInteractions(catalog);
    }

    @Test
    void aCatalogOutageIsReportedClearly() {
        when(catalog.search(any())).thenThrow(new CatalogUnavailableException(new RuntimeException("down")));

        Map<String, Object> r = resultOf(handler.handle(call("search_public_events", Map.of())));

        assertThat(r.get("isError")).isEqualTo(true);
        assertThat(textOf(r)).contains("indisponible");
    }

    @Test
    void anUnknownToolAnswersInvalidParams() {
        Map<String, Object> e = errorOf(handler.handle(call("create_booking", Map.of())));

        assertThat(e.get("code")).isEqualTo(-32602);
        verifyNoInteractions(catalog);
    }
}