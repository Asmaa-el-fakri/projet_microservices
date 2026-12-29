package com.ticketflow.aiassistantservice.llm;

import com.ticketflow.aiassistantservice.mcp.McpUnavailableException;
import com.ticketflow.aiassistantservice.mcp.ToolExecutor;
import com.ticketflow.aiassistantservice.model.ToolNames;
import com.ticketflow.aiassistantservice.model.ToolResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

// Outils proposés au modèle (Spring AI). Le modèle choisit l'outil et ses arguments ; le service décide :
// - les contraintes explicites de l'utilisateur (ville, catégorie, gratuit, prix, dates) remplacent celles du modèle ;
// - les deux premiers outils passent par le serveur MCP (validation stricte, événements publiés seulement) ;
// - le troisième appelle booking-service avec le jeton du client, que le modèle ne voit jamais.
public class AssistantTools {

    private static final Logger log = LoggerFactory.getLogger(AssistantTools.class);
    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final int MAX_BOOKINGS = 10;

    private final ToolExecutor tools;
    private final BookingsClient bookings;
    private final String bearerToken;
    private final Map<String, Object> enforced;

    public AssistantTools(ToolExecutor tools, BookingsClient bookings, String bearerToken) {
        this(tools, bookings, bearerToken, Map.of());
    }

    public AssistantTools(ToolExecutor tools, BookingsClient bookings, String bearerToken,
                          Map<String, Object> enforcedFilters) {
        this.tools = tools;
        this.bookings = bookings;
        this.bearerToken = bearerToken;
        this.enforced = enforcedFilters == null ? Map.of() : enforcedFilters;
    }

    @Tool(description = "Recherche des événements publiés dans le catalogue public. Tous les paramètres sont "
            + "facultatifs. Pour les événements gratuits, passe maxPrice = 0. Les concerts et festivals sont de "
            + "catégorie Musique. Renvoie la liste complète des événements trouvés.")
    public String searchPublicEvents(
            @ToolParam(description = "Mots-clés du titre ou du résumé", required = false) String q,
            @ToolParam(description = "Ville, par exemple Casablanca", required = false) String city,
            @ToolParam(description = "Catégorie : Musique, Sport, Formation, Spectacle ou Salon", required = false) String category,
            @ToolParam(description = "Date minimale au format AAAA-MM-JJ", required = false) String dateFrom,
            @ToolParam(description = "Date maximale au format AAAA-MM-JJ", required = false) String dateTo,
            @ToolParam(description = "Prix minimum en MAD", required = false) Double minPrice,
            @ToolParam(description = "Prix maximum en MAD (0 pour les événements gratuits)", required = false) Double maxPrice,
            @ToolParam(description = "Nombre de résultats, de 1 à 10", required = false) Integer limit) {
        Map<String, Object> args = new LinkedHashMap<>();
        put(args, "q", q);
        put(args, "city", city);
        put(args, "category", category);
        put(args, "dateFrom", dateFrom);
        put(args, "dateTo", dateTo);
        put(args, "minPrice", minPrice);
        put(args, "maxPrice", maxPrice);
        put(args, "limit", limit);
        // Seuls les NOMS des arguments sont journalisés, jamais leurs valeurs
        log.info("Outil {} propose par le modele, arguments : {}", ToolNames.SEARCH, args.keySet());
        // Le service décide : ce que l'utilisateur a explicitement demandé l'emporte sur le choix du modèle
        args.putAll(enforced);
        if (args.get("minPrice") instanceof Number min && args.get("maxPrice") instanceof Number max
                && min.doubleValue() > max.doubleValue()) {
            args.remove("minPrice");
        }
        return call(ToolNames.SEARCH, args);
    }

    @Tool(description = "Donne le détail public d'un événement publié (date, lieu, prix, capacité) à partir de son identifiant numérique.")
    public String getPublicEvent(
            @ToolParam(description = "Identifiant numérique de l'événement") Long id) {
        Map<String, Object> args = new LinkedHashMap<>();
        put(args, "id", id);
        log.info("Outil {} propose par le modele", ToolNames.GET);
        return call(ToolNames.GET, args);
    }

    @Tool(description = "Liste les réservations de l'utilisateur connecté (les 10 plus récentes) : numéro, événement, "
            + "nombre de places, montant et état. Demande que l'utilisateur soit connecté dans l'application web.")
    public String getMyBookings() {
        if (bearerToken == null || bearerToken.isBlank()) {
            return "Impossible : l'utilisateur n'est pas connecté. Il peut consulter ses réservations en se connectant "
                    + "à l'application web et en utilisant l'assistant de l'application.";
        }
        try {
            List<Map<String, Object>> list = bookings.mine(bearerToken);
            if (list.isEmpty()) {
                return "Aucune réservation.";
            }
            return list.stream().limit(MAX_BOOKINGS).map(AssistantTools::describe)
                    .collect(Collectors.joining("\n"));
        } catch (RuntimeException e) {
            return "Le service des réservations est momentanément indisponible.";
        }
    }

    private String call(String name, Map<String, Object> args) {
        try {
            ToolResult result = tools.call(name, args);
            if (result.error()) {
                return result.text() == null || result.text().isBlank() ? "(erreur de l'outil)" : result.text();
            }
            if (ToolNames.SEARCH.equals(name)) {
                return formatSearch(args, result.structured());
            }
            return formatDetail(result.structured(), result.text());
        } catch (McpUnavailableException e) {
            return "Le catalogue d'événements est momentanément indisponible.";
        } catch (RuntimeException e) {
            return "L'outil n'a pas pu être exécuté.";
        }
    }

    // Résultat compact, avec les critères rappelés : un petit modèle s'y trompe beaucoup moins qu'avec du JSON
    private static String formatSearch(Map<String, Object> args, Map<String, Object> structured) {
        List<Object> events = structured != null && structured.get("events") instanceof List<?> l
                ? new ArrayList<>(l) : List.of();
        String criteria = criteria(args);
        if (events.isEmpty()) {
            return "Aucun événement publié ne correspond aux critères (" + criteria
                    + "). Ne propose aucun autre événement.";
        }
        StringBuilder sb = new StringBuilder("Résultat : " + events.size() + " événement(s) publié(s) pour les critères ("
                + criteria + "). Liste complète, ne cite que ces événements :");
        for (Object o : events) {
            if (o instanceof Map<?, ?> e) {
                sb.append("\n#").append(e.get("id"))
                        .append(" | ").append(e.get("title"))
                        .append(" | ").append(e.get("category"))
                        .append(" | ").append(e.get("city"))
                        .append(" | ").append(when(e.get("eventDate")))
                        .append(" | ").append(priceLabel(e.get("price")));
            }
        }
        return sb.toString();
    }

    private static String formatDetail(Map<String, Object> e, String fallback) {
        if (e == null) {
            return fallback == null ? "" : fallback;
        }
        return "Événement #" + e.get("id") + " : " + e.get("title")
                + "\nRésumé : " + e.get("summary")
                + "\nDate : " + when(e.get("eventDate"))
                + "\nLieu : " + e.get("venue") + ", " + e.get("city")
                + "\nCatégorie : " + e.get("category")
                + "\nPrix : " + priceLabel(e.get("price"))
                + "\nCapacité : " + e.get("capacity") + " places au total"
                + "\nRéservation : dans l'application, après connexion.";
    }

    private static String criteria(Map<String, Object> args) {
        List<String> parts = new ArrayList<>();
        label(parts, args, "city", "ville");
        label(parts, args, "category", "catégorie");
        label(parts, args, "q", "mots-clés");
        label(parts, args, "dateFrom", "à partir du");
        label(parts, args, "dateTo", "jusqu'au");
        if (args.get("minPrice") != null) {
            parts.add("prix min=" + amount(args.get("minPrice")) + " MAD");
        }
        if (args.get("maxPrice") != null) {
            parts.add("prix max=" + amount(args.get("maxPrice")) + " MAD");
        }
        return parts.isEmpty() ? "aucun filtre" : String.join(" ; ", parts);
    }

    private static void label(List<String> parts, Map<String, Object> args, String key, String label) {
        if (args.get(key) != null) {
            parts.add(label + "=" + args.get(key));
        }
    }

    private static String when(Object iso) {
        if (iso == null) {
            return "";
        }
        try {
            return FORMAT.format(Instant.parse(String.valueOf(iso)).atZone(ZONE));
        } catch (DateTimeParseException e) {
            return String.valueOf(iso);
        }
    }

    // 150.0 devient "150", 45.99 reste "45.99"
    private static String amount(Object value) {
        try {
            return new BigDecimal(String.valueOf(value)).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            return String.valueOf(value);
        }
    }

    private static String priceLabel(Object value) {
        if (value == null) {
            return "";
        }
        try {
            return new BigDecimal(String.valueOf(value)).signum() == 0 ? "GRATUIT" : amount(value) + " MAD";
        } catch (NumberFormatException e) {
            return String.valueOf(value);
        }
    }

    private static void put(Map<String, Object> args, String key, Object value) {
        if (value == null || (value instanceof String s && s.isBlank())) {
            return;
        }
        args.put(key, value);
    }

    // Jamais d'identifiant de paiement ni de donnée inutile
    private static String describe(Map<String, Object> b) {
        return "Réservation n° " + b.get("id") + " · événement n° " + b.get("eventId") + " · " + b.get("quantity")
                + " place(s) · " + b.get("totalPrice") + " MAD · état " + b.get("status")
                + " · créée le " + b.get("createdAt");
    }
}