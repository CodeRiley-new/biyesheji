package com.example.elderhealthexam.assistant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * AI 助手两阶段确认请求。
 */
@Data
@Schema(description = "AI 助手确认预约请求")
public class AssistantConfirmRequest {

    @Schema(description = "待确认动作令牌")
    private String confirmationId;
}
