package com.ticketflow.aiassistantservice.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.ticketflow.aiassistantservice.model.ToolNames;
import com.ticketflow.aiassistantservice.model.ToolResult;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class McpToolClientTest {

    private static final String URL = "http://mcp-tool-server/mcp";
    private static final String INIT = """
            {"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2025-06-18","capabilities":{"tools":{}},
             "serverInfo":{"name":"x","version":"1"}}}
            """;
    private static final String FOUND = """
            {"jsonrpc":"2.0","id":2,"result":{"content":[{"type":"text","text":"{}"}],
             "structuredContent":{"count":1,"events":[{"id":2,"title":"Festival Jazz"}]},"isError":false}}
            """;
    private static final String TOOL_ERROR = """
            {"jsonrpc":"2.0","id":2,"result":{"content":[{"type":"text","text":"Événement introuvable."}],
             "isError":true}}
            """;

    MockRestServiceServer server;
    McpToolClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://mcp-tool-server");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new McpToolClient(builder.build(), "key");
    }

    private void expectHandshake() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-API-Key", "key"))
                .andExpect(content().string(containsString("\"method\":\"initialize\"")))
                .andRespond(withSuccess(INIT, MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL))
                .andExpect(content().string(containsString("notifications/initialized")))
                .andRespond(withStatus(HttpStatus.ACCEPTED));
    }

    private void expectCall(String response) {
        server.expect(requestTo(URL))
                .andExpect(header("X-API-Key", "key"))
                .andExpect(content().string(allOf(containsString("\"method\":\"tools/call\""),
                        containsString(ToolNames.SEARCH), containsString("Casablanca"))))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }

    @Test
    void doesTheHandshakeThenCallsTheTool() {
        expectHandshake();
        expectCall(FOUND);

        ToolResult result = client.call(ToolNames.SEARCH, Map.of("city", "Casablanca"));

        assertThat(result.error()).isFalse();
        assertThat(result.structured()).containsEntry("count", 1);
        server.verify();
    }

    @Test
    void theHandshakeIsDoneOnlyOnce() {
        expectHandshake();
        expectCall(FOUND);
        expectCall(FOUND);

        client.call(ToolNames.SEARCH, Map.of("city", "Casablanca"));
        client.call(ToolNames.SEARCH, Map.of("city", "Casablanca"));

        server.verify();
    }

    @Test
    void refusesAToolOutsideTheAllowlist() {
        assertThatThrownBy(() -> client.call("create_booking", Map.of()))
                .isInstanceOf(IllegalArgumentException.class);

        server.verify();
    }

    @Test
    void aToolErrorIsReturnedAsAnErrorResult() {
        expectHandshake();
        expectCall(TOOL_ERROR);

        ToolResult result = client.call(ToolNames.SEARCH, Map.of("city", "Casablanca"));

        assertThat(result.error()).isTrue();
        assertThat(result.text()).contains("introuvable");
    }

    @Test
    void aRefusedKeyMeansTheToolServerIsUnavailable() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.call(ToolNames.SEARCH, Map.of("city", "Casablanca")))
                .isInstanceOf(McpUnavailableException.class);
    }

    @Test
    void aMissingKeyIsRefusedBeforeAnyRequest() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://mcp-tool-server");
        MockRestServiceServer other = MockRestServiceServer.bindTo(builder).build();
        McpToolClient noKey = new McpToolClient(builder.build(), "");

        assertThatThrownBy(() -> noKey.call(ToolNames.SEARCH, Map.of()))
                .isInstanceOf(McpUnavailableException.class);

        other.verify();
    }
}