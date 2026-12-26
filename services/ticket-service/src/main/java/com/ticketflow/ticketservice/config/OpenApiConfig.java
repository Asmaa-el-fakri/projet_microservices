package com.ticketflow.ticketservice.config;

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
    OpenAPI ticketOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TicketFlow - ticket-service")
                        .version("v1")
                        .description("Billets émis après la confirmation d'une réservation (événement Kafka "
                                + "BookingConfirmed). Le Gateway expose ces routes sous /api/v1/tickets. "
                                + "Un client ne voit que ses billets ; le contrôle à l'entrée est réservé "
                                + "aux rôles ORGANIZER et ADMIN."))
                .components(new Components().addSecuritySchemes("bearer-jwt",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer-jwt"));
    }
}