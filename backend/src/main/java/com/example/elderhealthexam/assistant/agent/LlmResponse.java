package com.example.elderhealthexam.assistant.agent;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 大模型响应。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LlmResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 模型返回的普通文本（tool_calls 场景下可能为空） */
    private String content;

    /** 工具调用列表 */
    private List<ToolCall> toolCalls;

    /** 提示 token 用量 */
    private Integer promptTokens;

    /** 生成 token 用量 */
    private Integer completionTokens;

    /** 总 token 用量 */
    private Integer totalTokens;

    /** 本次调用耗时（毫秒） */
    private long latencyMs;

    /**
     * 模型请求执行的一个工具。
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ToolCall implements Serializable {

        private static final long serialVersionUID = 1L;

        /** tool_call 唯一 ID */
        private String id;

        /** 工具名称 */
        private String name;

        /** 工具参数 JSON 字符串 */
        private String arguments;
    }
}
