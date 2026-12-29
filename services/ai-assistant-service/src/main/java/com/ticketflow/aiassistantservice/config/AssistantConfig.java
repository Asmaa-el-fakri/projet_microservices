package com.ticketflow.aiassistantservice.config;

import com.ticketflow.aiassistantservice.conversation.ConversationStore;
import com.ticketflow.aiassistantservice.llm.BookingsClient;
import com.ticketflow.aiassistantservice.llm.ConversationHistory;
import com.ticketflow.aiassistantservice.llm.RateLimiter;
import com.ticketflow.aiassistantservice.llm.RestBookingsClient;
import com.ticketflow.aiassistantservice.mcp.McpToolClient;
import com.ticketflow.aiassistantservice.mcp.ToolExecutor;
import com.ticketflow.aiassistantservice.model.AssistantModel;
import com.ticketflow.aiassistantservice.model.LocalAssistantModel;
import com.ticketflow.aiassistantservice.telegram.UpdateDeduplicator;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class AssistantConfig {

    // Aucun bean RestClient.Builder @LoadBalanced : voir DiscoveryUriInterceptor.
    // La clé de service vient de la variable d'environnement TICKETFLOW_MCP_API_KEY, jamais du dépôt.
    @Bean
    ToolExecutor toolExecutor(DiscoveryClient discovery,
                              @Value("${ticketflow.assistant.mcp-service:mcp-tool-server}") String service,
                              @Value("${ticketflow.mcp.api-key:}") String apiKey) {
        return new McpToolClient(client(discovery, service), apiKey);
    }

    // Lecture des réservations du client avec son propre jeton (booking-service vérifie le propriétaire)
    @Bean
    BookingsClient bookingsClient(DiscoveryClient discovery,
                                  @Value("${ticketflow.assistant.booking-service:booking-service}") String service) {
        return new RestBookingsClient(client(discovery, service));
    }

    // Le moteur à règles est toujours là : modèle par défaut, et repli si le modèle de langage échoue.
    // "ollama" active en plus Spring AI (voir SpringAiAssistant).
    @Bean
    AssistantModel assistantModel(@Value("${ticketflow.assistant.model:local}") String model,
                                  @Value("${ticketflow.assistant.web-url:http://localhost:4200}") String webUrl) {
        if (!"local".equals(model) && !"ollama".equals(model)) {
            throw new IllegalStateException("Modèle inconnu : " + model + " (valeurs : local, ollama)");
        }
        return new LocalAssistantModel(webUrl);
    }

    @Bean
    ConversationStore conversationStore(@Value("${ticketflow.assistant.context-ttl:PT30M}") Duration ttl) {
        return new ConversationStore(ttl, 10_000, Clock.systemUTC());
    }

    // Les 6 derniers échanges (texte), en mémoire vive, pour le modèle de langage
    @Bean
    ConversationHistory conversationHistory(@Value("${ticketflow.assistant.context-ttl:PT30M}") Duration ttl) {
        return new ConversationHistory(ttl, 6, 10_000, Clock.systemUTC());
    }

    @Bean
    RateLimiter rateLimiter(@Value("${ticketflow.assistant.rate-limit-per-minute:20}") int perMinute) {
        return new RateLimiter(perMinute, Duration.ofMinutes(1), Clock.systemUTC());
    }

    @Bean
    UpdateDeduplicator updateDeduplicator() {
        return new UpdateDeduplicator(10_000);
    }

    private static RestClient client(DiscoveryClient discovery, String service) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder()
                .baseUrl("http://" + service)
                .requestFactory(factory)
                .requestInterceptor(new DiscoveryUriInterceptor(discovery))
                .build();
    }
}