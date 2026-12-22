package com.example.elderhealthexam.assistant.agent;

import java.util.List;
import java.util.Map;

/**
 * 大模型客户端抽象。
 * <p>第一版使用 OpenAI Chat Completions 兼容协议，方法保持非流式，确保 tool_calls 解析稳定。</p>
 */
public interface LlmClient {

    /**
     * 当前客户端是否已配置（base-url / api-key / model 均非空）。
     */
    boolean isConfigured();

    /**
     * 调用大模型。
     *
     * @param messages OpenAI 协议的消息列表
     * @param tools    OpenAI 协议的工具定义列表
     * @return 模型响应（包含文本和/或 tool_calls）
     * @throws LlmException 模型调用失败时抛出
     */
    LlmResponse chat(List<Map<String, Object>> messages, List<Map<String, Object>> tools);
}
