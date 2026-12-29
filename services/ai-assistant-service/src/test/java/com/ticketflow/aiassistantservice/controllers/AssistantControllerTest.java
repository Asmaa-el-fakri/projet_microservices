package com.ticketflow.aiassistantservice.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.aiassistantservice.conversation.ConversationIds;
import com.ticketflow.aiassistantservice.service.AssistantService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class AssistantControllerTest {

    @Mock
    AssistantService assistant;

    AssistantController controller;

    private final Jwt jwt = Jwt.withTokenValue("tok").header("alg", "none").subject("user-1").build();

    @BeforeEach
    void setUp() {
        controller = new AssistantController(assistant);
    }

    @Test
    void chatAnswersWithTheConversationOfTheTokenOwner() {
        when(assistant.handle(ConversationIds.of("web", "user-1"), "bonjour", "tok")).thenReturn("Salut");

        AssistantController.ChatResponse r =
                controller.chat(new AssistantController.ChatRequest("bonjour"), jwt);

        assertThat(r.reply()).isEqualTo("Salut");
    }

    @Test
    void aBlankMessageAnswers400() {
        assertThatThrownBy(() -> controller.chat(new AssistantController.ChatRequest("  "), jwt))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(400));

        verifyNoInteractions(assistant);
    }

    @Test
    void resetClearsTheConversationOfTheTokenOwner() {
        assertThat(controller.reset(jwt).getStatusCode().value()).isEqualTo(204);

        verify(assistant).reset(ConversationIds.of("web", "user-1"));
    }
}