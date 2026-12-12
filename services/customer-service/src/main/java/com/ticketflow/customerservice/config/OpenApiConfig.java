package com.ticketflow.customerservice.config;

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
    OpenAPI customerOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TicketFlow - customer-service")
                        .version("v1")
                        .description("Comptes et profils clients. Le Gateway expose ces routes sous "
                                + "/api/v1/customers (l'ancien préfixe /api/customers reste accepté). "
                                + "Le profil (/me) demande un jeton, la gestion des comptes le rôle ADMIN."))
                .components(new Components().addSecuritySchemes("bearer-jwt",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer-jwt"));
    }
}