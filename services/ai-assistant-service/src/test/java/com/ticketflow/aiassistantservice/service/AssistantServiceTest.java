package com.ticketflow.aiassistantservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.aiassistantservice.conversation.ConversationStore;
import com.ticketflow.aiassistantservice.mcp.McpUnavailableException;
import com.ticketflow.aiassistantservice.mcp.ToolExecutor;
import com.ticketflow.aiassistantservice.model.AssistantModel;
import com.ticketflow.aiassistantservice.model.Decision;
import com.ticketflow.aiassistantservice.model.Language;
import com.ticketflow.aiassistantservice.model.ToolNames;
import com.ticketflow.aiassistantservice.model.ToolResult;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AssistantServiceTest {

    @Mock
    AssistantModel model;

    @Mock
    ToolExecutor tools;

    ConversationStore store = new ConversationStore(Duration.ofMinutes(30), 100, Clock.systemUTC());
    AssistantService service;

    @BeforeEach
    void setUp() {
        service = new AssistantService(model, tools, store);
    }

    @Test
    void aDirectReplyIsReturnedAsIs() {
        when(model.decide(eq("bonjour"), eq(Language.FR), anyList())).thenReturn(new Decision.Reply("Salut"));

        assertThat(service.handle("c1", "bonjour")).isEqualTo("Salut");

        verifyNoInteractions(tools);
    }

    @Test
    void aToolCallIsExecutedAndTheListedEventsAreRemembered() {
        Map<String, Object> args = Map.of("city", "Rabat");
        when(model.decide(eq("événements à Rabat"), eq(Language.FR), anyList()))
                .thenReturn(new Decision.CallTool(ToolNames.SEARCH, args));
        ToolResult result = new ToolResult(false, "x",
                Map.of("events", List.of(Map.of("id", 2), Map.of("id", 5))));
        when(tools.call(ToolNames.SEARCH, args)).thenReturn(result);
        when(model.summarize(ToolNames.SEARCH, result, Language.FR)).thenReturn("Voici");

        String answer = service.handle("c1", "événements à Rabat");

        assertThat(answer).isEqualTo("Voici");
        assertThat(store.lastEventIds("c1")).containsExactly(2L, 5L);
    }

    @Test
    void aToolOutsideTheAllowlistIsNeverExecuted() {
        when(model.decide(eq("réserve"), eq(Language.FR), anyList()))
                .thenReturn(new Decision.CallTool("create_booking", Map.of()));

        String answer = service.handle("c1", "réserve");

        assertThat(answer).contains("ne peux pas");
        verifyNoInteractions(tools);
    }

    @Test
    void anUnavailableToolServerIsReportedClearly() {
        Map<String, Object> args = Map.of("city", "Rabat");
        when(model.decide(eq("événements à Rabat"), eq(Language.FR), anyList()))
                .thenReturn(new Decision.CallTool(ToolNames.SEARCH, args));
        when(tools.call(ToolNames.SEARCH, args)).thenThrow(new McpUnavailableException("down", null));

        String answer = service.handle("c1", "événements à Rabat");

        assertThat(answer).contains("indisponible");
        verify(model, never()).summarize(eq(ToolNames.SEARCH), org.mockito.ArgumentMatchers.any(), eq(Language.FR));
    }

    @Test
    void aTooLongMessageIsRefusedWithoutCallingTheModel() {
        String answer = service.handle("c1", "x".repeat(AssistantService.MAX_MESSAGE + 1));

        assertThat(answer).contains("trop long");
        verifyNoInteractions(model, tools);
    }

    @Test
    void resetClearsTheContext() {
        store.remember("c1", List.of(1L, 2L));

        String answer = service.handle("c1", "/reset");

        assertThat(answer).contains("effacé");
        assertThat(store.lastEventIds("c1")).isEmpty();
        verifyNoInteractions(model);
    }

    @Test
    void startIsTreatedAsAGreeting() {
        when(model.decide(eq("bonjour"), eq(Language.FR), anyList())).thenReturn(new Decision.Reply("Bonjour !"));

        assertThat(service.handle("c1", "/start")).isEqualTo("Bonjour !");
    }
}