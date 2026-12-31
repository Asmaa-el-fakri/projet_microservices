package com.ticketflow.customerservice.config;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.FilterChain;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class AuditFilterTest {

    private final AuditFilter filter = new AuditFilter();
    private ch.qos.logback.classic.Logger auditLogger;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        auditLogger = (ch.qos.logback.classic.Logger) LoggerFactory.getLogger("AUDIT");
        auditLogger.setLevel(Level.INFO);
        appender = new ListAppender<>();
        appender.start();
        auditLogger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        auditLogger.detachAppender(appender);
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    private static void login(String sub, String... roles) {
        Jwt jwt = Jwt.withTokenValue("tok").header("alg", "none").subject(sub).build();
        List<GrantedAuthority> authorities = Arrays.stream(roles)
                .map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r))
                .toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, authorities));
    }

    private List<String> lines() {
        return appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private static FilterChain ok() {
        return (req, res) -> {
        };
    }

    @Test
    void aPublicationIsAuditedWithActorRolesActionResourceAndCorrelation() throws Exception {
        login("organizer-1", "ORGANIZER", "default-roles-ticketflow");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/events/5/publish");
        request.addHeader("X-Correlation-Id", "corr-123");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, ok());

        assertThat(lines()).hasSize(1);
        assertThat(lines().get(0)).startsWith("AUDIT")
                .contains("actor=organizer-1").contains("roles=ORGANIZER").doesNotContain("default-roles")
                .contains("action=POST").contains("resource=/api/events/5/publish")
                .contains("status=200").contains("correlationId=corr-123");
        assertThat(response.getHeader("X-Correlation-Id")).isEqualTo("corr-123");
    }

    @Test
    void aReadOnlyRequestIsNotAudited() throws Exception {
        login("organizer-1", "ORGANIZER");

        filter.doFilter(new MockHttpServletRequest("GET", "/api/events"), new MockHttpServletResponse(), ok());

        assertThat(lines()).isEmpty();
    }

    @Test
    void theQueryStringIsNeverLogged() throws Exception {
        login("organizer-1", "ORGANIZER");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/events");
        request.setQueryString("token=secret-value");

        filter.doFilter(request, new MockHttpServletResponse(), ok());

        assertThat(lines()).hasSize(1);
        assertThat(lines().get(0)).doesNotContain("secret-value").contains("resource=/api/events ");
    }

    @Test
    void aTicketCheckIsAuditedButTheCodeIsMasked() throws Exception {
        login("organizer-1", "ORGANIZER");
        String code = "abcdefghijklmnopqrstuvwxyz012345";

        filter.doFilter(new MockHttpServletRequest("GET", "/api/tickets/verify/" + code),
                new MockHttpServletResponse(), ok());

        assertThat(lines()).hasSize(1);
        assertThat(lines().get(0)).contains("resource=/api/tickets/verify/{redacted}").doesNotContain(code);
    }

    @Test
    void withoutAuthenticationTheActorIsAnonymous() throws Exception {
        filter.doFilter(new MockHttpServletRequest("POST", "/api/events"), new MockHttpServletResponse(), ok());

        assertThat(lines().get(0)).contains("actor=anonymous").contains("roles= ");
    }

    @Test
    void anInvalidCorrelationHeaderIsReplacedByAGeneratedOne() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/events");
        request.addHeader("X-Correlation-Id", "mauvaise valeur !");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, ok());

        assertThat(response.getHeader("X-Correlation-Id")).matches("[0-9a-f-]{36}");
        assertThat(lines().get(0)).doesNotContain("mauvaise");
    }

    @Test
    void aFailureIsAuditedAndRethrown() {
        login("client-1", "CLIENT");
        FilterChain denied = (req, res) -> {
            throw new AccessDeniedException("refus");
        };

        assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest("POST", "/api/events"),
                new MockHttpServletResponse(), denied)).isInstanceOf(AccessDeniedException.class);

        assertThat(lines()).hasSize(1);
        assertThat(lines().get(0)).contains("actor=client-1").contains("error=AccessDeniedException");
    }
}