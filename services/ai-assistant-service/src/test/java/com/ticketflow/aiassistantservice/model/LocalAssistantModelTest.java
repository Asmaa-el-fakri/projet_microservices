package com.ticketflow.aiassistantservice.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LocalAssistantModelTest {

    LocalAssistantModel model;

    @BeforeEach
    void setUp() {
        model = new LocalAssistantModel("http://localhost:4200");
    }

    private Decision decide(String message) {
        return model.decide(message, Language.detect(message), List.of());
    }

    private Decision.CallTool callOf(String message) {
        Decision d = decide(message);
        assertThat(d).isInstanceOf(Decision.CallTool.class);
        return (Decision.CallTool) d;
    }

    private String replyOf(String message) {
        Decision d = decide(message);
        assertThat(d).isInstanceOf(Decision.Reply.class);
        return ((Decision.Reply) d).text();
    }

    @Test
    void searchesByCity() {
        Decision.CallTool c = callOf("Quels événements à Casablanca ?");

        assertThat(c.name()).isEqualTo(ToolNames.SEARCH);
        assertThat(c.arguments()).containsEntry("city", "Casablanca");
    }

    @Test
    void searchesByCategoryAndFree() {
        Decision.CallTool c = callOf("Concerts gratuits à Rabat");

        assertThat(c.arguments()).containsEntry("city", "Rabat").containsEntry("category", "Musique")
                .containsEntry("maxPrice", 0);
    }

    @Test
    void searchesWithAMaximumPrice() {
        Decision.CallTool c = callOf("Sport moins de 100 MAD");

        assertThat(c.arguments()).containsEntry("category", "Sport").containsEntry("maxPrice", 100);
    }

    @Test
    void searchesWithAPriceRange() {
        Decision.CallTool c = callOf("Événements plus de 50 et moins de 200");

        assertThat(c.arguments()).containsEntry("minPrice", 50).containsEntry("maxPrice", 200);
    }

    @Test
    void searchesBetweenTwoDates() {
        Decision.CallTool c = callOf("Événements après 2027-07-01 avant 2027-08-01");

        assertThat(c.arguments()).containsEntry("dateFrom", "2027-07-01").containsEntry("dateTo", "2027-08-01");
    }

    @Test
    void aSingleDateWithBeforeIsAnUpperBound() {
        Decision.CallTool c = callOf("Événements avant 2027-08-01");

        assertThat(c.arguments()).containsEntry("dateTo", "2027-08-01").doesNotContainKey("dateFrom");
    }

    @Test
    void searchesWithQuotedText() {
        Decision.CallTool c = callOf("Cherche \"jazz\" à Casablanca");

        assertThat(c.arguments()).containsEntry("q", "jazz").containsEntry("city", "Casablanca");
    }

    @Test
    void asksForTheDetailOfAnEventById() {
        Decision.CallTool c = callOf("Détail de l'événement 2");

        assertThat(c.name()).isEqualTo(ToolNames.GET);
        assertThat(c.arguments()).containsEntry("id", 2L);
    }

    @Test
    void anOrdinalDesignatesTheLastListedEvents() {
        Decision d = model.decide("Le deuxième", Language.FR, List.of(7L, 9L, 11L));

        assertThat(d).isInstanceOf(Decision.CallTool.class);
        assertThat(((Decision.CallTool) d).arguments()).containsEntry("id", 9L);
    }

    @Test
    void anOrdinalWithoutAListAsksForOne() {
        assertThat(replyOf("Le premier")).contains("liste");
    }

    @Test
    void refusesToBookPayOrCancel() {
        assertThat(replyOf("Je veux réserver 2 places")).contains("ni réserver").contains("application");
    }

    @Test
    void refusesToBookInEnglishToo() {
        assertThat(replyOf("I want to book 2 tickets")).contains("can't book");
    }

    @Test
    void personalRequestsGoToTheApplication() {
        assertThat(replyOf("Montre-moi mes réservations")).contains("application").contains("/bookings");
    }

    @Test
    void aSearchForPaidEventsIsNotMistakenForAPayment() {
        Decision.CallTool c = callOf("Quels événements payants ?");

        assertThat(c.name()).isEqualTo(ToolNames.SEARCH);
    }

    @Test
    void greetsInFrench() {
        assertThat(replyOf("Bonjour")).contains("Bonjour").contains("événements");
    }

    @Test
    void greetsInEnglish() {
        assertThat(replyOf("Hello")).contains("Hello").contains("events");
    }

    @Test
    void helpListsExamples() {
        assertThat(replyOf("Aide")).contains("Exemples").contains("/reset");
    }

    @Test
    void anUnknownMessageGetsAGentleFallback() {
        assertThat(replyOf("blabla xyz")).contains("pas compris");
    }

    @Test
    void aBlankMessageGetsTheHelp() {
        assertThat(replyOf("   ")).contains("Exemples");
    }

    @Test
    void searchesInEnglish() {
        Decision.CallTool c = callOf("show me free events in Rabat");

        assertThat(c.arguments()).containsEntry("city", "Rabat").containsEntry("maxPrice", 0);
    }

    @Test
    void summarizesASearchWithPricesAndDates() {
        ToolResult result = new ToolResult(false, "", Map.of("count", 2, "events", List.of(
                Map.of("id", 2, "title", "Festival Jazz", "category", "Musique", "city", "Casablanca",
                        "eventDate", "2027-07-01T19:00:00Z", "price", 150.0),
                Map.of("id", 1, "title", "Conférence Java", "category", "Formation", "city", "Casablanca",
                        "eventDate", "2027-07-25T10:00:00Z", "price", 0))));

        String text = model.summarize(ToolNames.SEARCH, result, Language.FR);

        assertThat(text).contains("2 événement(s)").contains("#2 Festival Jazz").contains("150 MAD")
                .contains("Gratuit").contains("01/07/2027");
    }

    @Test
    void summarizesAnEmptySearch() {
        ToolResult result = new ToolResult(false, "", Map.of("count", 0, "events", List.of()));

        assertThat(model.summarize(ToolNames.SEARCH, result, Language.FR)).contains("Aucun événement");
    }

    @Test
    void summarizesADetailWithTheLinkToBook() {
        ToolResult result = new ToolResult(false, "", Map.of("id", 2, "title", "Festival Jazz",
                "summary", "Soirée jazz", "eventDate", "2027-07-01T19:00:00Z", "city", "Casablanca",
                "venue", "Théâtre", "category", "Musique", "price", 150, "capacity", 500));

        String text = model.summarize(ToolNames.GET, result, Language.FR);

        assertThat(text).contains("Capacité : 500").contains("http://localhost:4200/events/2/book");
    }

    @Test
    void reportsAToolError() {
        ToolResult result = new ToolResult(true, "Événement introuvable ou non publié.", null);

        assertThat(model.summarize(ToolNames.GET, result, Language.FR))
                .startsWith("Je n'ai pas pu répondre").contains("introuvable");
    }
}