package com.ticketflow.aiassistantservice.llm;

import com.ticketflow.aiassistantservice.mcp.ToolExecutor;
import com.ticketflow.aiassistantservice.model.Language;
import com.ticketflow.aiassistantservice.model.LocalAssistantModel;
import java.util.Map;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// Assistant fondé sur Spring AI et un modèle Ollama local (ticketflow.assistant.model=ollama).
// Le modèle propose, le service décide : il ne dispose que des trois outils de AssistantTools, et le service
// impose les contraintes explicites de l'utilisateur à ses recherches.
@Component
@ConditionalOnProperty(name = "ticketflow.assistant.model", havingValue = "ollama")
public class SpringAiAssistant implements LlmAssistant {

    private final ChatClient chatClient;
    private final ToolExecutor tools;
    private final BookingsClient bookings;
    private final ConversationHistory history;
    // Sert seulement à lire les contraintes du message (l'adresse web n'est pas utilisée ici)
    private final LocalAssistantModel rules = new LocalAssistantModel("http://localhost:4200");

    public SpringAiAssistant(ChatClient.Builder builder, ToolExecutor tools, BookingsClient bookings,
                             ConversationHistory history) {
        this.chatClient = builder.defaultSystem(PromptBuilder.SYSTEM).build();
        this.tools = tools;
        this.bookings = bookings;
        this.history = history;
    }

    @Override
    public String answer(String conversationId, String message, Language language, String bearerToken) {
        String prompt = PromptBuilder.userPrompt(history.render(conversationId), message, language);
        Map<String, Object> enforced = rules.explicitFilters(message);
        String reply;
        try {
            reply = chatClient.prompt()
                    .user(prompt)
                    .tools(new AssistantTools(tools, bookings, bearerToken, enforced))
                    .call()
                    .content();
        } catch (RuntimeException e) {
            throw new LlmUnavailableException(e);
        }
        String clean = PlainText.clean(reply);
        if (clean.isBlank()) {
            throw new LlmUnavailableException(null);
        }
        history.append(conversationId, message, clean);
        return clean;
    }

    @Override
    public void forget(String conversationId) {
        history.reset(conversationId);
    }
}