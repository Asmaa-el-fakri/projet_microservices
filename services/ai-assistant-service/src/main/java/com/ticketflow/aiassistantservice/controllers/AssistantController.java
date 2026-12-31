package com.ticketflow.aiassistantservice.controllers;

import com.ticketflow.aiassistantservice.conversation.ConversationIds;
import com.ticketflow.aiassistantservice.service.AssistantService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

// Canal web de l'assistant : l'identité vient du jeton, la conversation est identifiée par une empreinte.
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    public record ChatRequest(String message) {
    }

    public record ChatResponse(String reply) {
    }

    private final AssistantService assistant;

    public AssistantController(AssistantService assistant) {
        this.assistant = assistant;
    }

    @PostMapping("/chat")
    public ChatResponse chat(@RequestBody ChatRequest request, @AuthenticationPrincipal Jwt jwt) {
        if (request == null || request.message() == null || request.message().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le message est vide");
        }
        if (request.message().length() > AssistantService.MAX_MESSAGE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Message trop long (" + AssistantService.MAX_MESSAGE + " caractères au plus)");
        }
        // Le jeton est transmis au service (outil « mes réservations ») : il n'est jamais montré au modèle
        return new ChatResponse(assistant.handle(ConversationIds.of("web", jwt.getSubject()),
                request.message(), jwt.getTokenValue()));
    }

    @PostMapping("/reset")
    public ResponseEntity<Void> reset(@AuthenticationPrincipal Jwt jwt) {
        assistant.reset(ConversationIds.of("web", jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }
}