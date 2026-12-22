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
 * AI 工具调用审计表 ai_tool_call。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("ai_tool_call")
@Schema(description = "AI 工具调用审计")
public class AiToolCall extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 会话 ID */
    @Schema(description = "会话 ID")
    private Long conversationId;

    /** 链路追踪 ID */
    @Schema(description = "traceId")
    private String traceId;

    /** 工具名称 */
    @Schema(description = "工具名称")
    private String toolName;

    /** 参数摘要（脱敏、截断） */
    @Schema(description = "参数摘要")
    private String arguments;

    /** 结果摘要（截断） */
    @Schema(description = "结果摘要")
    private String resultSummary;

    /** 是否成功：1-成功，0-失败 */
    @Schema(description = "是否成功")
    private Integer success;

    /** 执行耗时（毫秒） */
    @Schema(description = "执行耗时（毫秒）")
    private Long latencyMs;
}
