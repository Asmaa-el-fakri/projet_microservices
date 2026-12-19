package com.ticketflow.mcptoolserver.config;

import com.ticketflow.mcptoolserver.catalog.EventCatalog;
import com.ticketflow.mcptoolserver.catalog.RestEventCatalog;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class CatalogConfig {

    // Résolution du nom de service par Eureka (comme les appels Feign de booking-service)
    @Bean
    @LoadBalanced
    RestClient.Builder loadBalancedRestClientBuilder() {
        return RestClient.builder();
    }

    @Bean
    EventCatalog eventCatalog(@LoadBalanced RestClient.Builder builder,
                              @Value("${ticketflow.mcp.catalog-service:event-service}") String service) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        return new RestEventCatalog(builder.baseUrl("http://" + service).requestFactory(factory).build());
    }
}