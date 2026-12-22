package com.example.elderhealthexam.assistant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * AI 助手对话请求。
 */
@Data
@Schema(description = "AI 助手对话请求")
public class AssistantChatRequest {

    @Schema(description = "会话 ID，为空表示新会话")
    private Long conversationId;

    @Schema(description = "用户消息")
    private String message;
}
