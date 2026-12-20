package com.ticketflow.aiassistantservice.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpRequest;

@ExtendWith(MockitoExtension.class)
class DiscoveryUriInterceptorTest {

    @Mock
    DiscoveryClient discovery;

    @Mock
    ClientHttpRequestExecution execution;

    @Mock
    ClientHttpResponse response;

    DiscoveryUriInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new DiscoveryUriInterceptor(discovery);
    }

    private static ServiceInstance instance(String host, int port) {
        return new DefaultServiceInstance("id-" + host, "event-service", host, port, false);
    }

    private static MockClientHttpRequest request(String url) {
        return new MockClientHttpRequest(HttpMethod.GET, URI.create(url));
    }

    @Test
    void replacesTheServiceNameByTheAddressOfAnInstanceAndKeepsTheQuery() throws Exception {
        when(discovery.getInstances("event-service")).thenReturn(List.of(instance("10.0.0.5", 8082)));
        when(execution.execute(any(HttpRequest.class), any(byte[].class))).thenReturn(response);

        interceptor.intercept(request("http://event-service/api/events?size=5&q=jazz%20rock"), new byte[0], execution);

        ArgumentCaptor<HttpRequest> captured = ArgumentCaptor.forClass(HttpRequest.class);
        verify(execution).execute(captured.capture(), any(byte[].class));
        assertThat(captured.getValue().getURI().toString())
                .isEqualTo("http://10.0.0.5:8082/api/events?size=5&q=jazz%20rock");
    }

    @Test
    void alternatesBetweenTheInstances() throws Exception {
        when(discovery.getInstances("event-service"))
                .thenReturn(List.of(instance("10.0.0.5", 8082), instance("10.0.0.6", 8082)));
        when(execution.execute(any(HttpRequest.class), any(byte[].class))).thenReturn(response);

        interceptor.intercept(request("http://event-service/api/events"), new byte[0], execution);
        interceptor.intercept(request("http://event-service/api/events"), new byte[0], execution);

        ArgumentCaptor<HttpRequest> captured = ArgumentCaptor.forClass(HttpRequest.class);
        verify(execution, times(2)).execute(captured.capture(), any(byte[].class));
        assertThat(captured.getAllValues()).extracting(r -> r.getURI().getHost())
                .containsExactly("10.0.0.5", "10.0.0.6");
    }

    @Test
    void failsClearlyWhenNoInstanceIsAvailable() {
        when(discovery.getInstances("event-service")).thenReturn(List.of());

        assertThatThrownBy(() -> interceptor.intercept(request("http://event-service/api/events"),
                new byte[0], execution))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("event-service");

        verifyNoInteractions(execution);
    }
}
