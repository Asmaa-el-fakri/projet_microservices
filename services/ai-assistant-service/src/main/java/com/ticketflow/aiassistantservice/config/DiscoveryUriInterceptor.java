package com.ticketflow.aiassistantservice.config;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.support.HttpRequestWrapper;
import org.springframework.web.util.UriComponentsBuilder;

// Remplace le nom de service d'une URL (http://mcp-tool-server/...) par l'adresse d'une instance connue
// d'Eureka, à tour de rôle. Ce n'est volontairement PAS un bean RestClient.Builder @LoadBalanced :
// le client Eureka s'en servirait aussi et chercherait « discovery-serveur » dans Eureka avant de
// pouvoir s'y enregistrer.
public class DiscoveryUriInterceptor implements ClientHttpRequestInterceptor {

    private final DiscoveryClient discovery;
    private final AtomicInteger next = new AtomicInteger();

    public DiscoveryUriInterceptor(DiscoveryClient discovery) {
        this.discovery = discovery;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        URI original = request.getURI();
        String service = original.getHost();
        List<ServiceInstance> instances = discovery.getInstances(service);
        if (instances == null || instances.isEmpty()) {
            throw new IOException("Aucune instance disponible pour le service " + service);
        }
        ServiceInstance chosen = instances.get(Math.floorMod(next.getAndIncrement(), instances.size()));
        URI target = UriComponentsBuilder.fromUri(original)
                .scheme(chosen.isSecure() ? "https" : "http")
                .host(chosen.getHost())
                .port(chosen.getPort())
                .build(true)
                .toUri();
        return execution.execute(new HttpRequestWrapper(request) {
            @Override
            public URI getURI() {
                return target;
            }
        }, body);
    }
}
