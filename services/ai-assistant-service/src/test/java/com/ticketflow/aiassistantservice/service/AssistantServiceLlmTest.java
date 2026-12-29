package com.ticketflow.aiassistantservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.aiassistantservice.conversation.ConversationStore;
import com.ticketflow.aiassistantservice.llm.LlmAssistant;
import com.ticketflow.aiassistantservice.llm.LlmUnavailableException;
import com.ticketflow.aiassistantservice.llm.RateLimiter;
import com.ticketflow.aiassistantservice.mcp.ToolExecutor;
import com.ticketflow.aiassistantservice.model.AssistantModel;
import com.ticketflow.aiassistantservice.model.Decision;
import com.ticketflow.aiassistantservice.model.Language;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AssistantServiceLlmTest {

    @Mock
    AssistantModel model;

    @Mock
    ToolExecutor tools;

    @Mock
    LlmAssistant llm;

    ConversationStore store = new ConversationStore(Duration.ofMinutes(30), 100, Clock.systemUTC());

    private AssistantService service(int maxPerMinute) {
        return new AssistantService(model, tools, store, Optional.of(llm),
                new RateLimiter(maxPerMinute, Duration.ofMinutes(1), Clock.systemUTC()));
    }

    @Test
    void aNormalQuestionGoesToTheLanguageModelWithTheUserToken() {
        when(llm.answer("c1", "événements à Rabat", Language.FR, "tok")).thenReturn("Voici");

        String answer = service(0).handle("c1", "événements à Rabat", "tok");

        assertThat(answer).isEqualTo("Voici");
        verifyNoInteractions(model);
    }

    @Test
    void fallsBackToTheRulesWhenTheLanguageModelFails() {
        when(llm.answer(any(), any(), any(), any())).thenThrow(new LlmUnavailableException(null));
        when(model.decide(eq("événements à Rabat"), eq(Language.FR), anyList()))
                .thenReturn(new Decision.Reply("Règles"));

        String answer = service(0).handle("c1", "événements à Rabat", null);

        assertThat(answer).isEqualTo("Règles");
    }

    @Test
    void anActionRequestNeverReachesTheLanguageModel() {
        when(model.decide(eq("je veux réserver 2 places"), eq(Language.FR), anyList()))
                .thenReturn(new Decision.Reply("Refus"));

        String answer = service(0).handle("c1", "je veux réserver 2 places", "tok");

        assertThat(answer).isEqualTo("Refus");
        verifyNoInteractions(llm);
    }

    @Test
    void aRateLimitedUserGetsAMessageWithoutAnyModelCall() {
        when(llm.answer(any(), any(), any(), any())).thenReturn("Voici");
        AssistantService limited = service(1);

        limited.handle("c1", "événements à Rabat", null);
        String second = limited.handle("c1", "événements à Rabat", null);

        assertThat(second).contains("Trop de messages");
        verify(llm, times(1)).answer(any(), any(), any(), any());
    }

    @Test
    void resetAlsoForgetsTheLanguageModelHistory() {
        String answer = service(0).handle("c1", "/reset", null);

        assertThat(answer).contains("effacé");
        verify(llm).forget("c1");
        verifyNoInteractions(model);
    }
}