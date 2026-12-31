package com.ticketflow.mcptoolserver.mcp;

import com.ticketflow.mcptoolserver.catalog.CatalogUnavailableException;
import com.ticketflow.mcptoolserver.catalog.EventCatalog;
import com.ticketflow.mcptoolserver.catalog.EventSummary;
import com.ticketflow.mcptoolserver.catalog.SearchCriteria;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

// Sous-ensemble MCP (Streamable HTTP, JSON-RPC 2.0) : initialize, ping, tools/list, tools/call.
@Component
public class McpHandler {

    static final String LATEST_VERSION = "2025-06-18";
    static final List<String> SUPPORTED_VERSIONS = List.of("2025-06-18", "2025-03-26");

    private static final int DEFAULT_LIMIT = 5;
    private static final int MAX_LIMIT = 10;
    private static final Set<String> SEARCH_KEYS =
            Set.of("q", "city", "category", "dateFrom", "dateTo", "minPrice", "maxPrice", "limit");
    // Lettres, chiffres, espace, apostrophe, point, virgule, tiret : rien qui puisse fabriquer une requête
    private static final Pattern TEXT = Pattern.compile("^[\\p{L}\\p{N} '’.,\\-]+$");

    private final EventCatalog catalog;
    private final JsonMapper json;

    public McpHandler(EventCatalog catalog, JsonMapper json) {
        this.catalog = catalog;
        this.json = json;
    }

    // Une notification (message sans "id") ne reçoit aucune réponse : Optional.empty().
    public Optional<Map<String, Object>> handle(Map<String, Object> request) {
        Object id = request.get("id");
        if (!"2.0".equals(request.get("jsonrpc")) || !(request.get("method") instanceof String method)) {
            return Optional.of(error(id, -32600, "Requête JSON-RPC invalide"));
        }
        if (!request.containsKey("id")) {
            return Optional.empty();
        }
        Object p = request.get("params");
        Map<String, Object> params = p instanceof Map<?, ?> raw ? asMap(raw) : Map.of();
        return Optional.of(switch (method) {
            case "initialize" -> result(id, initialize(params));
            case "ping" -> result(id, Map.of());
            case "tools/list" -> result(id, Map.of("tools", ToolDefinitions.all()));
            case "tools/call" -> callTool(id, params);
            default -> error(id, -32601, "Méthode inconnue : " + method);
        });
    }

    private Map<String, Object> initialize(Map<String, Object> params) {
        String version = params.get("protocolVersion") instanceof String v && SUPPORTED_VERSIONS.contains(v)
                ? v : LATEST_VERSION;
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("protocolVersion", version);
        r.put("capabilities", Map.of("tools", Map.of("listChanged", false)));
        r.put("serverInfo", Map.of("name", "ticketflow-mcp-tool-server", "version", "1.0.0"));
        r.put("instructions", "Outils en lecture seule sur le catalogue public de TicketFlow. "
                + "Aucune réservation, aucun paiement, aucune donnée personnelle.");
        return r;
    }

    private Map<String, Object> callTool(Object id, Map<String, Object> params) {
        if (!(params.get("name") instanceof String name)) {
            return error(id, -32602, "Nom d'outil manquant");
        }
        Object a = params.get("arguments");
        Map<String, Object> args;
        if (a == null) {
            args = Map.of();
        } else if (a instanceof Map<?, ?> raw) {
            args = asMap(raw);
        } else {
            return error(id, -32602, "arguments doit être un objet");
        }
        try {
            if (ToolDefinitions.SEARCH.equals(name)) {
                return result(id, toolSuccess(searchEvents(args)));
            }
            if (ToolDefinitions.GET.equals(name)) {
                return result(id, toolSuccess(getEvent(args)));
            }
            return error(id, -32602, "Outil inconnu : " + name);
        } catch (ToolException e) {
            return result(id, toolError(e.getMessage()));
        } catch (CatalogUnavailableException e) {
            return result(id, toolError(
                    "Le catalogue d'événements est momentanément indisponible. Réessaie dans quelques instants."));
        }
    }

    private Map<String, Object> searchEvents(Map<String, Object> args) {
        requireOnly(args, SEARCH_KEYS);
        SearchCriteria c = new SearchCriteria(
                text(args, "q", 100), text(args, "city", 60), text(args, "category", 60),
                date(args, "dateFrom"), date(args, "dateTo"),
                price(args, "minPrice"), price(args, "maxPrice"), limit(args));
        if (c.minPrice() != null && c.maxPrice() != null && c.minPrice().compareTo(c.maxPrice()) > 0) {
            throw new ToolException("minPrice ne peut pas dépasser maxPrice.");
        }
        if (c.dateFrom() != null && c.dateTo() != null && c.dateFrom().isAfter(c.dateTo())) {
            throw new ToolException("dateFrom ne peut pas être après dateTo.");
        }
        List<Map<String, Object>> events = catalog.search(c).stream()
                .limit(c.limit())
                .map(e -> eventMap(e, false))
                .toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("count", events.size());
        out.put("events", events);
        return out;
    }

    private Map<String, Object> getEvent(Map<String, Object> args) {
        requireOnly(args, Set.of("id"));
        if (!(args.get("id") instanceof Number n) || !isInteger(n) || n.longValue() <= 0) {
            throw new ToolException("id doit être un nombre entier positif.");
        }
        EventSummary event = catalog.find(n.longValue())
                .orElseThrow(() -> new ToolException("Événement introuvable ou non publié."));
        return eventMap(event, true);
    }

    private static Map<String, Object> eventMap(EventSummary e, boolean detail) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.id());
        m.put("title", e.title());
        m.put("summary", e.summary());
        m.put("eventDate", e.eventDate());
        m.put("city", e.city());
        m.put("venue", e.venue());
        m.put("category", e.category());
        m.put("price", e.price());
        m.put("currency", "MAD");
        if (detail) {
            m.put("capacity", e.capacity());
        }
        return m;
    }

    // --- Validation stricte des arguments ---------------------------------------------------

    private static void requireOnly(Map<String, Object> args, Set<String> allowed) {
        for (String key : args.keySet()) {
            if (!allowed.contains(key)) {
                throw new ToolException("Argument inconnu : " + key + ". Arguments acceptés : " + allowed + ".");
            }
        }
    }

    private static String text(Map<String, Object> args, String key, int max) {
        Object v = args.get(key);
        if (v == null) {
            return null;
        }
        if (!(v instanceof String s)) {
            throw new ToolException(key + " doit être une chaîne de caractères.");
        }
        String t = s.trim();
        if (t.isEmpty()) {
            return null;
        }
        if (t.length() > max) {
            throw new ToolException(key + " est trop long (" + max + " caractères au plus).");
        }
        if (!TEXT.matcher(t).matches()) {
            throw new ToolException(key + " contient des caractères non autorisés.");
        }
        return t;
    }

    private static LocalDate date(Map<String, Object> args, String key) {
        Object v = args.get(key);
        if (v == null) {
            return null;
        }
        if (!(v instanceof String s)) {
            throw new ToolException(key + " doit être une date au format AAAA-MM-JJ.");
        }
        try {
            return LocalDate.parse(s.trim());
        } catch (DateTimeParseException e) {
            throw new ToolException(key + " doit être une date au format AAAA-MM-JJ.");
        }
    }

    private static BigDecimal price(Map<String, Object> args, String key) {
        Object v = args.get(key);
        if (v == null) {
            return null;
        }
        if (!(v instanceof Number n)) {
            throw new ToolException(key + " doit être un nombre.");
        }
        BigDecimal value = new BigDecimal(n.toString());
        if (value.signum() < 0) {
            throw new ToolException(key + " ne peut pas être négatif.");
        }
        return value;
    }

    private static int limit(Map<String, Object> args) {
        Object v = args.get("limit");
        if (v == null) {
            return DEFAULT_LIMIT;
        }
        if (!(v instanceof Number n) || !isInteger(n) || n.longValue() < 1 || n.longValue() > MAX_LIMIT) {
            throw new ToolException("limit doit être un entier entre 1 et " + MAX_LIMIT + ".");
        }
        return n.intValue();
    }

    private static boolean isInteger(Number n) {
        double d = n.doubleValue();
        return !Double.isNaN(d) && !Double.isInfinite(d) && d == Math.rint(d);
    }

    // --- Enveloppes JSON-RPC et résultats d'outil --------------------------------------------

    private Map<String, Object> toolSuccess(Map<String, Object> structured) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("content", List.of(Map.of("type", "text", "text", json.writeValueAsString(structured))));
        r.put("structuredContent", structured);
        r.put("isError", false);
        return r;
    }

    private static Map<String, Object> toolError(String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("content", List.of(Map.of("type", "text", "text", message)));
        r.put("isError", true);
        return r;
    }

    private static Map<String, Object> result(Object id, Object result) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("jsonrpc", "2.0");
        r.put("id", id);
        r.put("result", result);
        return r;
    }

    private static Map<String, Object> error(Object id, int code, String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("jsonrpc", "2.0");
        r.put("id", id);
        r.put("error", Map.of("code", code, "message", message));
        return r;
    }

    private static Map<String, Object> asMap(Map<?, ?> raw) {
        Map<String, Object> copy = new LinkedHashMap<>();
        raw.forEach((k, v) -> copy.put(String.valueOf(k), v));
        return copy;
    }
}