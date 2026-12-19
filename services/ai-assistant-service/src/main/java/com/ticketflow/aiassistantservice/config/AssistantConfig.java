package com.ticketflow.aiassistantservice.config;

import com.ticketflow.aiassistantservice.conversation.ConversationStore;
import com.ticketflow.aiassistantservice.mcp.McpToolClient;
import com.ticketflow.aiassistantservice.mcp.ToolExecutor;
import com.ticketflow.aiassistantservice.model.AssistantModel;
import com.ticketflow.aiassistantservice.model.LocalAssistantModel;
import com.ticketflow.aiassistantservice.telegram.UpdateDeduplicator;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class AssistantConfig {

    // Résolution du nom de service par Eureka
    @Bean
    @LoadBalanced
    RestClient.Builder loadBalancedRestClientBuilder() {
        return RestClient.builder();
    }

    // La clé de service vient de la variable d'environnement TICKETFLOW_MCP_API_KEY, jamais du dépôt.
    @Bean
    ToolExecutor toolExecutor(@LoadBalanced RestClient.Builder builder,
                              @Value("${ticketflow.assistant.mcp-service:mcp-tool-server}") String service,
                              @Value("${ticketflow.mcp.api-key:}") String apiKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(5));
        return new McpToolClient(builder.baseUrl("http://" + service).requestFactory(factory).build(), apiKey);
    }

    // Seul le modèle "local" est fourni. Un LLM cloud se branche en implémentant AssistantModel.
    @Bean
    AssistantModel assistantModel(@Value("${ticketflow.assistant.model:local}") String model,
                                  @Value("${ticketflow.assistant.web-url:http://localhost:4200}") String webUrl) {
        if (!"local".equals(model)) {
            throw new IllegalStateException("Modèle inconnu : " + model + " (seul « local » est fourni)");
        }
        return new LocalAssistantModel(webUrl);
    }

    @Bean
    ConversationStore conversationStore(@Value("${ticketflow.assistant.context-ttl:PT30M}") Duration ttl) {
        return new ConversationStore(ttl, 10_000, Clock.systemUTC());
    }

    @Bean
    UpdateDeduplicator updateDeduplicator() {
        return new UpdateDeduplicator(10_000);
    }
}