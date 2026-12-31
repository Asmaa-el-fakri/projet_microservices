package com.ticketflow.customerservice.config;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

// Journal d'audit (FR-020) : une ligne par opération qui modifie des données, avec acteur, rôles, action,
// ressource, horodatage, statut et corrélation. Jamais de jeton, de corps de requête, de paramètre d'URL
// ni de code de billet.
// Limite : une requête refusée par les règles d'URL de Spring Security n'arrive pas jusqu'ici.
@Component
public class AuditFilter extends OncePerRequestFilter {

    public static final String CORRELATION_HEADER = "X-Correlation-Id";

    private static final Logger audit = LoggerFactory.getLogger("AUDIT");
    private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final Set<String> BUSINESS_ROLES = Set.of("CLIENT", "ORGANIZER", "ADMIN");
    private static final String TICKET_CHECK = "/api/tickets/verify/";
    private static final int MAX_SEGMENT = 24;
    private static final int MAX_PATH = 200;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String correlationId = correlationId(request);
        response.setHeader(CORRELATION_HEADER, correlationId);
        MDC.put("correlationId", correlationId);
        String error = null;
        try {
            chain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException e) {
            error = e.getClass().getSimpleName();
            throw e;
        } finally {
            try {
                if (audited(request)) {
                    audit.info("AUDIT time={} actor={} roles={} action={} resource={} status={}{} correlationId={}",
                            Instant.now(), actor(), roles(), request.getMethod(), resource(request),
                            response.getStatus(), error == null ? "" : " error=" + error, correlationId);
                }
            } finally {
                MDC.remove("correlationId");
            }
        }
    }

    private static boolean audited(HttpServletRequest request) {
        String path = request.getRequestURI() == null ? "" : request.getRequestURI();
        return !SAFE_METHODS.contains(request.getMethod()) || path.startsWith(TICKET_CHECK);
    }

    private static String correlationId(HttpServletRequest request) {
        String header = request.getHeader(CORRELATION_HEADER);
        return header != null && VALID_ID.matcher(header).matches() ? header : UUID.randomUUID().toString();
    }

    private static String actor() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a instanceof JwtAuthenticationToken token && token.isAuthenticated()) {
            Jwt jwt = token.getToken();
            String sub = jwt.getSubject();
            return sub != null && VALID_ID.matcher(sub).matches() ? sub : "unknown";
        }
        return "anonymous";
    }

    private static String roles() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null) {
            return "";
        }
        return a.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(x -> x.startsWith("ROLE_"))
                .map(x -> x.substring(5))
                .filter(BUSINESS_ROLES::contains)
                .sorted()
                .collect(Collectors.joining(","));
    }

    // Chemin sans paramètres d'URL ; tout segment long (code de billet, jeton) est masqué.
    private static String resource(HttpServletRequest request) {
        String path = request.getRequestURI() == null ? "" : request.getRequestURI();
        StringBuilder out = new StringBuilder();
        for (String segment : path.split("/", -1)) {
            if (out.length() > 0 || !segment.isEmpty()) {
                out.append('/');
            }
            out.append(segment.length() >= MAX_SEGMENT ? "{redacted}" : segment);
        }
        String result = out.toString();
        return result.length() > MAX_PATH ? result.substring(0, MAX_PATH) : result;
    }
}
