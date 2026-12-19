package com.ticketflow.mcptoolserver.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.mcptoolserver.mcp.McpHandler;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
class McpControllerTest {

    private static final Map<String, Object> BODY = Map.of("jsonrpc", "2.0", "id", 1, "method", "ping");

    @Mock
    McpHandler handler;

    McpController controller;

    @BeforeEach
    void setUp() {
        controller = new McpController(handler, "secret");
    }

    @Test
    void aValidKeyReachesTheHandler() {
        when(handler.handle(any())).thenReturn(Optional.of(Map.of("jsonrpc", "2.0", "id", 1, "result", Map.of())));

        ResponseEntity<Object> r = controller.post(BODY, "secret", null);

        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(r.getBody()).isNotNull();
        verify(handler).handle(BODY);
    }

    @Test
    void aNotificationAnswers202() {
        when(handler.handle(any())).thenReturn(Optional.empty());

        ResponseEntity<Object> r = controller.post(BODY, "secret", null);

        assertThat(r.getStatusCode().value()).isEqualTo(202);
    }

    @Test
    void aWrongKeyAnswers401() {
        ResponseEntity<Object> r = controller.post(BODY, "autre", null);

        assertThat(r.getStatusCode().value()).isEqualTo(401);
        verifyNoInteractions(handler);
    }

    @Test
    void aMissingKeyAnswers401() {
        ResponseEntity<Object> r = controller.post(BODY, null, null);

        assertThat(r.getStatusCode().value()).isEqualTo(401);
        verifyNoInteractions(handler);
    }

    @Test
    void anUnconfiguredKeyRefusesEverything() {
        McpController open = new McpController(handler, "");

        assertThat(open.post(BODY, "", null).getStatusCode().value()).isEqualTo(401);
        assertThat(open.post(BODY, null, null).getStatusCode().value()).isEqualTo(401);
        verifyNoInteractions(handler);
    }

    @Test
    void aRequestWithAnOriginIsRefused() {
        ResponseEntity<Object> r = controller.post(BODY, "secret", "http://evil.example");

        assertThat(r.getStatusCode().value()).isEqualTo(403);
        verifyNoInteractions(handler);
    }
}