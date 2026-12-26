package com.ticketflow.aiassistantservice.mcp;

public class McpUnavailableException extends RuntimeException {

    public McpUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}