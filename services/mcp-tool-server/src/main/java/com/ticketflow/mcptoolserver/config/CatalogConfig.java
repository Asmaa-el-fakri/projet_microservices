package com.ticketflow.mcptoolserver.config;

import com.ticketflow.mcptoolserver.catalog.EventCatalog;
import com.ticketflow.mcptoolserver.catalog.RestEventCatalog;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class CatalogConfig {

    // Aucun bean RestClient.Builder @LoadBalanced : voir DiscoveryUriInterceptor.
    @Bean
    EventCatalog eventCatalog(DiscoveryClient discovery,
                              @Value("${ticketflow.mcp.catalog-service:event-service}") String service) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        RestClient client = RestClient.builder()
                .baseUrl("http://" + service)
                .requestFactory(factory)
                .requestInterceptor(new DiscoveryUriInterceptor(discovery))
                .build();
        return new RestEventCatalog(client);
    }
}