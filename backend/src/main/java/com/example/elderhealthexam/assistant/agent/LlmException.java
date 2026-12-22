package com.example.elderhealthexam.assistant.agent;

/**
 * 大模型调用异常。
 * <p>消息内容为面向用户的友好提示，不携带密钥、请求体等敏感信息。</p>
 */
public class LlmException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public LlmException(String message) {
        super(message);
    }
}
