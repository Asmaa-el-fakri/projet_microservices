package com.ticketflow.aiassistantservice.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class RestBookingsClientTest {

    MockRestServiceServer server;
    RestBookingsClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://booking-service");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new RestBookingsClient(builder.build());
    }

    @Test
    void sendsTheUserTokenAndParsesTheBookings() {
        server.expect(requestTo("http://booking-service/api/bookings"))
                .andExpect(header("Authorization", "Bearer tok"))
                .andRespond(withSuccess("[{\"id\":1,\"eventId\":2,\"status\":\"CONFIRMED\"}]",
                        MediaType.APPLICATION_JSON));

        List<Map<String, Object>> list = client.mine("tok");

        assertThat(list).hasSize(1);
        assertThat(list.get(0)).containsEntry("status", "CONFIRMED");
        server.verify();
    }

    @Test
    void aRefusedTokenRaisesAnError() {
        server.expect(requestTo("http://booking-service/api/bookings"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.mine("bad")).isInstanceOf(RestClientException.class);
    }
}