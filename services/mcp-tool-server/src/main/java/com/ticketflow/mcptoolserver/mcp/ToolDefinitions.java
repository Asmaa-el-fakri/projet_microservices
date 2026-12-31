package com.ticketflow.mcptoolserver.mcp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Catalogue versionné des outils : schéma d'entrée strict (additionalProperties = false).
public final class ToolDefinitions {

    public static final String SEARCH = "search_public_events";
    public static final String GET = "get_public_event";

    private ToolDefinitions() {
    }

    public static List<Map<String, Object>> all() {
        return List.of(search(), get());
    }

    private static Map<String, Object> search() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("q", prop("string", "Mots-clés (titre ou résumé), 100 caractères au plus"));
        props.put("city", prop("string", "Ville"));
        props.put("category", prop("string", "Catégorie (Musique, Sport, Formation, Spectacle, Salon...)"));
        props.put("dateFrom", prop("string", "Date minimale, au format AAAA-MM-JJ"));
        props.put("dateTo", prop("string", "Date maximale, au format AAAA-MM-JJ"));
        props.put("minPrice", prop("number", "Prix minimum en MAD"));
        props.put("maxPrice", prop("number", "Prix maximum en MAD"));
        props.put("limit", prop("integer", "Nombre maximal de résultats, de 1 à 10 (5 par défaut)"));
        return tool(SEARCH,
                "Recherche des événements publiés dans le catalogue public. Tous les critères sont facultatifs. "
                        + "Renvoie une liste bornée de résumés (jamais de données personnelles).",
                schema(props, List.of()));
    }

    private static Map<String, Object> get() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("id", prop("integer", "Identifiant de l'événement (nombre entier positif)"));
        return tool(GET,
                "Détail public d'un événement publié (date, lieu, prix, capacité). "
                        + "Un événement non publié est traité comme introuvable.",
                schema(props, List.of("id")));
    }

    private static Map<String, Object> prop(String type, String description) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("type", type);
        p.put("description", description);
        return p;
    }

    private static Map<String, Object> schema(Map<String, Object> props, List<String> required) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("type", "object");
        s.put("properties", props);
        if (!required.isEmpty()) {
            s.put("required", required);
        }
        s.put("additionalProperties", false);
        return s;
    }

    private static Map<String, Object> tool(String name, String description, Map<String, Object> inputSchema) {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("name", name);
        t.put("description", description);
        t.put("inputSchema", inputSchema);
        t.put("annotations", Map.of("readOnlyHint", true));
        return t;
    }
}