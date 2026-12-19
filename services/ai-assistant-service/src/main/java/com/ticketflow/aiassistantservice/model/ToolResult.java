package com.ticketflow.aiassistantservice.model;

import java.util.Map;

public record ToolResult(boolean error, String text, Map<String, Object> structured) {
}