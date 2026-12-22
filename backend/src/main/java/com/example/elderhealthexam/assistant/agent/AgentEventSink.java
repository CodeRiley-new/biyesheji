package com.example.elderhealthexam.assistant.agent;

/**
 * Agent 事件输出通道（对应 SSE 事件）。
 */
@FunctionalInterface
public interface AgentEventSink {

    /**
     * 发送一个事件。
     *
     * @param event 事件名：delta / tool / confirmation / done / error
     * @param data  事件数据（会被序列化为 JSON）
     */
    void emit(String event, Object data);
}
