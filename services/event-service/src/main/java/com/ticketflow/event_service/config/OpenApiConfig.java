package com.ticketflow.event_service.config;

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
    OpenAPI eventOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TicketFlow - event-service")
                        .version("v1")
                        .description("Catalogue d'événements. Le Gateway expose ces routes sous /api/v1/events "
                                + "(l'ancien préfixe /api/events reste accepté). "
                                + "La consultation est publique, la gestion demande le rôle ORGANIZER."))
                .components(new Components().addSecuritySchemes("bearer-jwt",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer-jwt"));
    }
}