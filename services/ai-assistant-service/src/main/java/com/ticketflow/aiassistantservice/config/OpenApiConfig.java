package com.ticketflow.aiassistantservice.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI assistantOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TicketFlow - ai-assistant-service")
                        .version("v1")
                        .description("Assistant conversationnel : questions sur les événements publics. "
                                + "Canal web (/api/v1/assistant/chat, jeton requis) et webhook Telegram "
                                + "(/webhooks/telegram, secret Telegram). Il ne réserve, ne paie et n'annule jamais."))
                .components(new Components().addSecuritySchemes("bearer-jwt",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer-jwt"));
    }
}