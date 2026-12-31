package com.ticketflow.aiassistantservice.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.aiassistantservice.mcp.McpUnavailableException;
import com.ticketflow.aiassistantservice.mcp.ToolExecutor;
import com.ticketflow.aiassistantservice.model.ToolNames;
import com.ticketflow.aiassistantservice.model.ToolResult;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AssistantToolsTest {

    @Mock
    ToolExecutor tools;

    @Mock
    BookingsClient bookings;

    @Captor
    ArgumentCaptor<Map<String, Object>> args;

    private static ToolResult emptySearch() {
        return new ToolResult(false, "{}", Map.of("count", 0, "events", List.of()));
    }

    @Test
    void searchSendsOnlyTheProvidedCriteriaAndRecallsThemInTheAnswer() {
        when(tools.call(eq(ToolNames.SEARCH), any())).thenReturn(emptySearch());

        String out = new AssistantTools(tools, bookings, null)
                .searchPublicEvents(null, "Casablanca", " ", null, null, null, 100.0, 3);

        verify(tools).call(eq(ToolNames.SEARCH), args.capture());
        assertThat(args.getValue()).containsOnlyKeys("city", "maxPrice", "limit")
                .containsEntry("city", "Casablanca").containsEntry("limit", 3);
        assertThat(out).contains("Aucun événement").contains("ville=Casablanca").contains("prix max=100 MAD")
                .contains("Ne propose aucun autre événement");
    }

    @Test
    void theExplicitConstraintsOfTheUserReplaceTheChoicesOfTheModel() {
        when(tools.call(eq(ToolNames.SEARCH), any())).thenReturn(emptySearch());

        new AssistantTools(tools, bookings, null, Map.of("city", "Rabat", "maxPrice", 0))
                .searchPublicEvents(null, "Casablanca", null, null, null, null, 100.0, null);

        verify(tools).call(eq(ToolNames.SEARCH), args.capture());
        assertThat(args.getValue()).containsEntry("city", "Rabat").containsEntry("maxPrice", 0);
    }

    @Test
    void aMinimumPriceAboveTheEnforcedMaximumIsDropped() {
        when(tools.call(eq(ToolNames.SEARCH), any())).thenReturn(emptySearch());

        new AssistantTools(tools, bookings, null, Map.of("maxPrice", 0))
                .searchPublicEvents(null, null, null, null, null, 50.0, null, null);

        verify(tools).call(eq(ToolNames.SEARCH), args.capture());
        assertThat(args.getValue()).containsEntry("maxPrice", 0).doesNotContainKey("minPrice");
    }

    @Test
    void theResultIsCompactAndMarksFreeEventsClearly() {
        ToolResult result = new ToolResult(false, "{}", Map.of("count", 2, "events", List.of(
                Map.of("id", 2, "title", "Festival Jazz", "category", "Musique", "city", "Casablanca",
                        "eventDate", "2027-07-01T19:00:00Z", "price", 150.0),
                Map.of("id", 1, "title", "Conférence Java", "category", "Formation", "city", "Casablanca",
                        "eventDate", "2027-07-25T10:00:00Z", "price", 0))));
        when(tools.call(eq(ToolNames.SEARCH), any())).thenReturn(result);

        String out = new AssistantTools(tools, bookings, null)
                .searchPublicEvents(null, "Casablanca", null, null, null, null, null, null);

        assertThat(out).contains("2 événement(s)").contains("Liste complète")
                .contains("#2 | Festival Jazz | Musique | Casablanca").contains("01/07/2027")
                .contains("150 MAD").contains("#1 | Conférence Java").contains("GRATUIT");
    }

    @Test
    void aToolErrorIsReturnedAsTextForTheModel() {
        when(tools.call(eq(ToolNames.SEARCH), any()))
                .thenReturn(new ToolResult(true, "dateFrom doit être une date au format AAAA-MM-JJ.", null));

        String out = new AssistantTools(tools, bookings, null)
                .searchPublicEvents(null, null, null, "demain", null, null, null, null);

        assertThat(out).isEqualTo("dateFrom doit être une date au format AAAA-MM-JJ.");
    }

    @Test
    void getPublicEventReturnsAReadableDetail() {
        Map<String, Object> event = Map.of("id", 2, "title", "Festival Jazz", "summary", "Soirée jazz",
                "eventDate", "2027-07-01T19:00:00Z", "city", "Casablanca", "venue", "Théâtre",
                "category", "Musique", "price", 150, "capacity", 500);
        when(tools.call(eq(ToolNames.GET), any())).thenReturn(new ToolResult(false, "{}", event));

        String out = new AssistantTools(tools, bookings, null).getPublicEvent(2L);

        verify(tools).call(ToolNames.GET, Map.of("id", 2L));
        assertThat(out).contains("Événement #2 : Festival Jazz").contains("Capacité : 500").contains("150 MAD");
    }

    @Test
    void anUnavailableToolServerIsReportedInsteadOfThrowing() {
        when(tools.call(any(), any())).thenThrow(new McpUnavailableException("down", null));

        String out = new AssistantTools(tools, bookings, null).getPublicEvent(2L);

        assertThat(out).contains("indisponible");
    }

    @Test
    void myBookingsWithoutATokenAsksToLogIn() {
        String out = new AssistantTools(tools, bookings, null).getMyBookings();

        assertThat(out).contains("pas connecté");
        verifyNoInteractions(bookings);
    }

    @Test
    void myBookingsUseTheTokenListAtMostTenAndNeverShowThePaymentId() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            Map<String, Object> b = new HashMap<>();
            b.put("id", i);
            b.put("eventId", 2);
            b.put("quantity", 1);
            b.put("totalPrice", 150);
            b.put("status", "CONFIRMED");
            b.put("createdAt", "2026-12-01T10:00:00Z");
            b.put("paymentId", 987654);
            list.add(b);
        }
        when(bookings.mine("tok")).thenReturn(list);

        String out = new AssistantTools(tools, bookings, "tok").getMyBookings();

        assertThat(out.split("\n")).hasSize(10);
        assertThat(out).contains("Réservation n° 1 ").doesNotContain("987654").doesNotContain("tok");
    }

    @Test
    void aFailureOfTheBookingServiceIsReported() {
        when(bookings.mine("tok")).thenThrow(new RuntimeException("down"));

        String out = new AssistantTools(tools, bookings, "tok").getMyBookings();

        assertThat(out).contains("indisponible");
    }
}