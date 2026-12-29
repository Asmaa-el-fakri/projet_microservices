package com.ticketflow.aiassistantservice.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Modèle local, sans clé ni réseau : règles sur le français et l'anglais. Remplaçable par un LLM.
public class LocalAssistantModel implements AssistantModel {

    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static final Map<String, String> CITIES = Map.ofEntries(
            Map.entry("casablanca", "Casablanca"), Map.entry("casa", "Casablanca"),
            Map.entry("rabat", "Rabat"), Map.entry("marrakech", "Marrakech"),
            Map.entry("tanger", "Tanger"), Map.entry("tangier", "Tanger"),
            Map.entry("agadir", "Agadir"), Map.entry("fes", "Fès"), Map.entry("meknes", "Meknès"),
            Map.entry("oujda", "Oujda"), Map.entry("tetouan", "Tétouan"), Map.entry("kenitra", "Kénitra"));

    private static final Map<String, String> CATEGORIES = Map.ofEntries(
            Map.entry("musique", "Musique"), Map.entry("music", "Musique"), Map.entry("concert", "Musique"),
            Map.entry("concerts", "Musique"), Map.entry("festival", "Musique"), Map.entry("festivals", "Musique"),
            Map.entry("sport", "Sport"), Map.entry("sports", "Sport"), Map.entry("foot", "Sport"),
            Map.entry("football", "Sport"), Map.entry("match", "Sport"), Map.entry("matchs", "Sport"),
            Map.entry("marathon", "Sport"),
            Map.entry("formation", "Formation"), Map.entry("formations", "Formation"),
            Map.entry("atelier", "Formation"), Map.entry("ateliers", "Formation"),
            Map.entry("workshop", "Formation"), Map.entry("training", "Formation"),
            Map.entry("spectacle", "Spectacle"), Map.entry("spectacles", "Spectacle"),
            Map.entry("humour", "Spectacle"), Map.entry("comedy", "Spectacle"),
            Map.entry("theatre", "Spectacle"), Map.entry("shows", "Spectacle"),
            Map.entry("salon", "Salon"), Map.entry("salons", "Salon"), Map.entry("expo", "Salon"),
            Map.entry("fair", "Salon"));

    private static final Map<String, Integer> ORDINALS = Map.ofEntries(
            Map.entry("premier", 0), Map.entry("premiere", 0), Map.entry("1er", 0), Map.entry("first", 0),
            Map.entry("1st", 0), Map.entry("deuxieme", 1), Map.entry("second", 1), Map.entry("seconde", 1),
            Map.entry("2eme", 1), Map.entry("2nd", 1), Map.entry("troisieme", 2), Map.entry("3eme", 2),
            Map.entry("third", 2), Map.entry("3rd", 2), Map.entry("quatrieme", 3), Map.entry("4eme", 3),
            Map.entry("fourth", 3), Map.entry("cinquieme", 4), Map.entry("5eme", 4), Map.entry("fifth", 4),
            Map.entry("dernier", -1), Map.entry("derniere", -1), Map.entry("last", -1));

    private static final Set<String> FREE = Set.of("gratuit", "gratuits", "gratuite", "gratuites", "free", "gratis");
    private static final Set<String> GREETINGS =
            Set.of("bonjour", "bonsoir", "salut", "salam", "slm", "hello", "hi", "hey", "coucou");
    private static final Set<String> HELP_WORDS = Set.of("aide", "aidez", "help", "assistance");
    private static final Set<String> PAY_WORDS = Set.of("pay", "paying", "payer", "paye", "payez", "payons");
    private static final List<String> ACTION_STEMS =
            List.of("reserv", "book", "achet", "buy", "annul", "cancel", "rembours", "refund", "commande");
    private static final List<String> SEARCH_STEMS = List.of("evenement", "event", "sortie", "soiree", "programme",
            "program", "cherch", "trouv", "search", "find", "list", "montr", "affich", "prochain", "upcoming",
            "disponible", "available", "show", "propos", "recommand", "suggest");
    private static final List<String> DETAIL_STEMS = List.of("detail", "plus", "info", "savoir", "parle", "tell",
            "more", "about", "presente", "decri", "describe");
    private static final List<String> BEFORE_STEMS = List.of("avant", "before", "until", "jusqu");
    private static final List<String> PERSONAL = List.of("mes reservations", "mes billets", "mes paiements",
            "mon compte", "ma reservation", "mon billet", "mon paiement", "mes commandes", "my bookings",
            "my tickets", "my payments", "my account", "my booking", "my ticket", "my payment", "my orders");

    private static final Pattern DETAIL_ID = Pattern.compile(
            "(?:\\b(?:evenement|event|id|numero|number|no|n|detail|details)\\b|#)\\s*(\\d{1,9})\\b");
    private static final Pattern MAX_PRICE = Pattern.compile(
            "\\b(?:moins de|moins que|max|maximum|under|below|inferieur a|jusqu a|up to)\\s+(\\d{1,6})\\b");
    private static final Pattern MIN_PRICE = Pattern.compile(
            "\\b(?:plus de|plus que|min|minimum|over|above|superieur a|at least)\\s+(\\d{1,6})\\b");
    private static final Pattern ISO_DATE = Pattern.compile("\\b(\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Pattern QUOTED = Pattern.compile("[\"“«]([^\"”»]{1,100})[\"”»]");

    private final String webUrl;

    public LocalAssistantModel(String webUrl) {
        this.webUrl = webUrl.endsWith("/") ? webUrl.substring(0, webUrl.length() - 1) : webUrl;
    }

    @Override
    public Decision decide(String message, Language lang, List<Long> lastEventIds) {
        String norm = Text.normalize(message);
        if (norm.isEmpty()) {
            return new Decision.Reply(help(lang));
        }
        List<String> words = Arrays.asList(norm.split(" "));

        if (PERSONAL.stream().anyMatch(norm::contains)) {
            return new Decision.Reply(personal(lang));
        }
        if (hasStem(words, ACTION_STEMS) || words.stream().anyMatch(PAY_WORDS::contains)) {
            return new Decision.Reply(refusal(lang));
        }
        if (words.size() <= 3 && words.stream().anyMatch(GREETINGS::contains)) {
            return new Decision.Reply(greeting(lang));
        }

        Matcher id = DETAIL_ID.matcher(norm);
        if (id.find()) {
            return new Decision.CallTool(ToolNames.GET, Map.of("id", Long.parseLong(id.group(1))));
        }

        Integer ordinal = null;
        for (String w : words) {
            if (ORDINALS.containsKey(w)) {
                ordinal = ORDINALS.get(w);
                break;
            }
        }
        if (ordinal != null && (words.size() <= 4 || hasStem(words, DETAIL_STEMS))) {
            if (lastEventIds.isEmpty()) {
                return new Decision.Reply(lang.pick(
                        "Je ne sais pas de quel événement tu parles : demande d'abord une liste, "
                                + "par exemple « événements à Casablanca ».",
                        "I don't know which event you mean: ask for a list first, "
                                + "for example \"events in Casablanca\"."));
            }
            int pos = ordinal == -1 ? lastEventIds.size() - 1 : ordinal;
            if (pos >= lastEventIds.size()) {
                return new Decision.Reply(lang.pick(
                        "La liste n'a que " + lastEventIds.size() + " événement(s).",
                        "The list has only " + lastEventIds.size() + " event(s)."));
            }
            return new Decision.CallTool(ToolNames.GET, Map.of("id", lastEventIds.get(pos)));
        }

        String city = firstMatch(words, CITIES);
        String category = firstMatch(words, CATEGORIES);
        boolean free = words.stream().anyMatch(FREE::contains);
        if (city != null || category != null || free || hasStem(words, SEARCH_STEMS)) {
            return new Decision.CallTool(ToolNames.SEARCH, searchArguments(message, norm, words, city, category, free));
        }

        if (words.stream().anyMatch(HELP_WORDS::contains) || norm.contains("que peux") || norm.contains("what can")
                || norm.contains("how does") || norm.contains("comment ca marche")) {
            return new Decision.Reply(help(lang));
        }
        return new Decision.Reply(lang.pick(
                "Je n'ai pas compris. Essaie par exemple « événements à Casablanca », « concerts gratuits » "
                        + "ou « détail 2 ». Écris « aide » pour voir les exemples.",
                "I didn't understand. Try for example \"events in Casablanca\", \"free concerts\" "
                        + "or \"details 2\". Write \"help\" to see the examples."));
    }

    private static Map<String, Object> searchArguments(String message, String norm, List<String> words,
                                                       String city, String category, boolean free) {
        Map<String, Object> args = new LinkedHashMap<>();
        if (city != null) {
            args.put("city", city);
        }
        if (category != null) {
            args.put("category", category);
        }
        Matcher quoted = QUOTED.matcher(message);
        if (quoted.find() && !quoted.group(1).isBlank()) {
            args.put("q", quoted.group(1).trim());
        }
        if (free) {
            args.put("maxPrice", 0);
        } else {
            Matcher max = MAX_PRICE.matcher(norm);
            if (max.find()) {
                args.put("maxPrice", Integer.parseInt(max.group(1)));
            }
            Matcher min = MIN_PRICE.matcher(norm);
            if (min.find()) {
                args.put("minPrice", Integer.parseInt(min.group(1)));
            }
        }
        List<LocalDate> dates = new ArrayList<>();
        Matcher dm = ISO_DATE.matcher(message);
        while (dm.find() && dates.size() < 2) {
            try {
                dates.add(LocalDate.parse(dm.group(1)));
            } catch (DateTimeParseException ignored) {
                // date impossible (2027-13-45) : ignorée
            }
        }
        if (!dates.isEmpty()) {
            if (dates.size() == 1 && hasStem(words, BEFORE_STEMS)) {
                args.put("dateTo", dates.get(0).toString());
            } else {
                args.put("dateFrom", dates.get(0).toString());
                if (dates.size() > 1) {
                    args.put("dateTo", dates.get(1).toString());
                }
            }
        }
        return args;
    }
    // Contraintes explicites de l'utilisateur (ville, catégorie, gratuit, prix, dates), lues par les règles.
    // Le service les impose aux appels d'outils proposés par un modèle de langage.
    public Map<String, Object> explicitFilters(String message) {
        String norm = Text.normalize(message);
        List<String> words = norm.isEmpty() ? List.of() : Arrays.asList(norm.split(" "));
        String city = firstMatch(words, CITIES);
        String category = firstMatch(words, CATEGORIES);
        boolean free = words.stream().anyMatch(FREE::contains);
        return searchArguments(message, norm, words, city, category, free);
    }
    @Override
    public String summarize(String toolName, ToolResult result, Language lang) {
        if (result.error()) {
            return lang.pick("Je n'ai pas pu répondre : ", "I couldn't answer: ") + result.text();
        }
        Map<String, Object> data = result.structured() == null ? Map.of() : result.structured();
        return switch (toolName) {
            case ToolNames.SEARCH -> summarizeSearch(data, lang);
            case ToolNames.GET -> summarizeDetail(data, lang);
            default -> lang.pick("Résultat reçu.", "Result received.");
        };
    }

    @SuppressWarnings("unchecked")
    private String summarizeSearch(Map<String, Object> data, Language lang) {
        List<Map<String, Object>> events = (List<Map<String, Object>>) data.getOrDefault("events", List.of());
        if (events.isEmpty()) {
            return lang.pick("Aucun événement publié ne correspond à ta recherche.",
                    "No published event matches your search.");
        }
        StringBuilder sb = new StringBuilder(lang.pick(events.size() + " événement(s) trouvé(s) :",
                events.size() + " event(s) found:"));
        for (Map<String, Object> e : events) {
            sb.append("\n- #").append(e.get("id")).append(' ').append(e.get("title"))
                    .append(" · ").append(e.get("category"))
                    .append(" · ").append(e.get("city"))
                    .append(" · ").append(when(e.get("eventDate")))
                    .append(" · ").append(price(e.get("price"), lang));
        }
        sb.append('\n').append(lang.pick(
                "Dis « détail 2 » (ou « le premier ») pour en savoir plus.",
                "Say \"details 2\" (or \"the first one\") to know more."));
        return sb.toString();
    }

    private String summarizeDetail(Map<String, Object> e, Language lang) {
        StringBuilder sb = new StringBuilder();
        sb.append('#').append(e.get("id")).append(' ').append(e.get("title"));
        sb.append('\n').append(e.get("summary"));
        sb.append('\n').append(lang.pick("Date : ", "Date: ")).append(when(e.get("eventDate")));
        sb.append('\n').append(lang.pick("Lieu : ", "Venue: ")).append(e.get("venue")).append(", ").append(e.get("city"));
        sb.append('\n').append(lang.pick("Catégorie : ", "Category: ")).append(e.get("category"));
        sb.append('\n').append(lang.pick("Prix : ", "Price: ")).append(price(e.get("price"), lang));
        sb.append('\n').append(lang.pick("Capacité : ", "Capacity: ")).append(e.get("capacity"))
                .append(lang.pick(" places au total", " seats in total"));
        sb.append("\n\n").append(lang.pick("Pour réserver (connexion requise) : ", "To book (login required): "))
                .append(webUrl).append("/events/").append(e.get("id")).append("/book");
        return sb.toString();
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

    private static String price(Object p, Language lang) {
        if (p == null) {
            return "";
        }
        try {
            BigDecimal v = new BigDecimal(String.valueOf(p));
            return v.signum() == 0 ? lang.pick("Gratuit", "Free") : v.stripTrailingZeros().toPlainString() + " MAD";
        } catch (NumberFormatException e) {
            return String.valueOf(p);
        }
    }

    private String help(Language lang) {
        return lang.pick(
                "Je peux chercher des événements publiés et te donner leurs détails. Exemples : « événements à "
                        + "Casablanca », « concerts gratuits », « sport moins de 100 », « détail 2 ». "
                        + "Je ne peux ni réserver, ni payer, ni annuler : cela se fait dans l'application ("
                        + webUrl + "). Écris /reset pour effacer le contexte de la conversation.",
                "I can search published events and give you their details. Examples: \"events in Casablanca\", "
                        + "\"free concerts\", \"sport under 100\", \"details 2\". I can't book, pay or cancel: "
                        + "that is done in the app (" + webUrl + "). Write /reset to clear the conversation context.");
    }

    private String greeting(Language lang) {
        return lang.pick(
                "Bonjour ! Je peux chercher des événements publiés et te donner leurs détails. "
                        + "Essaie « événements à Casablanca » ou écris « aide ».",
                "Hello! I can search published events and give you their details. "
                        + "Try \"events in Casablanca\" or write \"help\".");
    }

    private String refusal(Language lang) {
        return lang.pick(
                "Je ne peux ni réserver, ni payer, ni annuler à ta place : ces actions demandent ta confirmation "
                        + "explicite dans l'application. Choisis un événement puis « Réserver » sur " + webUrl
                        + ". Je peux en revanche chercher des événements et te donner leurs détails.",
                "I can't book, pay or cancel on your behalf: these actions need your explicit confirmation in the "
                        + "app. Pick an event then \"Book\" on " + webUrl
                        + ". I can however search events and give you their details.");
    }

    private String personal(Language lang) {
        return lang.pick(
                "Je ne consulte pas tes réservations, billets ou paiements : cette partie est réservée à "
                        + "l'application, après connexion. Ouvre " + webUrl + "/bookings ou " + webUrl + "/tickets.",
                "I don't look at your bookings, tickets or payments: that part is reserved to the app, after login. "
                        + "Open " + webUrl + "/bookings or " + webUrl + "/tickets.");
    }

    private static boolean hasStem(List<String> words, List<String> stems) {
        for (String w : words) {
            for (String s : stems) {
                if (w.startsWith(s)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String firstMatch(List<String> words, Map<String, String> dictionary) {
        for (String w : words) {
            String v = dictionary.get(w);
            if (v != null) {
                return v;
            }
        }
        return null;
    }
}