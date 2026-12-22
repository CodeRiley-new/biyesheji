package com.example.elderhealthexam.assistant.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.example.elderhealthexam.entity.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/**
 * AI 会话消息表 ai_message。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("ai_message")
@Schema(description = "AI 助手会话消息")
public class AiMessage extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 会话 ID */
    @Schema(description = "会话 ID")
    private Long conversationId;

    /** 角色：system/user/assistant/tool */
    @Schema(description = "角色")
    private String role;

    /** 消息文本 */
    @Schema(description = "消息内容")
    private String content;

    /** assistant 消息的 tool_calls JSON */
    @Schema(description = "tool_calls JSON")
    private String toolCalls;

    /** tool 消息关联的 tool_call id */
    @Schema(description = "tool_call_id")
    private String toolCallId;

    /** 工具名称（tool 消息） */
    @Schema(description = "工具名称")
    private String name;
}
