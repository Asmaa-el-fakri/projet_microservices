package com.ticketflow.notificationservice.config;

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
    OpenAPI notificationOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TicketFlow - notification-service")
                        .version("v1")
                        .description("Notifications du client, créées à partir des événements Kafka "
                                + "(réservation, paiement, billets). Le Gateway expose ces routes sous "
                                + "/api/v1/notifications. Un client ne voit que ses notifications. "
                                + "Les messages invalides sont envoyés dans le topic ticketflow.notification.dlt."))
                .components(new Components().addSecuritySchemes("bearer-jwt",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer-jwt"));
    }
}