package com.example.elderhealthexam.assistant.agent;

import lombok.Data;

/**
 * 工具执行上下文。
 * <p>身份信息全部来源于当前登录用户，由后端注入，绝不读取模型参数中的 userId。</p>
 */
@Data
public class ToolContext {

    /** 当前登录用户 ID */
    private Long userId;

    /** 当前登录用户名 */
    private String username;

    /** 当前用户角色 */
    private String role;

    /** 当前会话 ID */
    private Long conversationId;

    /** 本轮链路追踪 ID */
    private String traceId;

    /** 事件通道：用于向前端推送 tool / confirmation 等 SSE 事件 */
    private AgentEventSink eventSink;

    /**
     * 向前端发送事件。
     */
    public void emit(String event, Object data) {
        if (eventSink != null) {
            eventSink.emit(event, data);
        }
    }
}
