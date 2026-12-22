package com.example.elderhealthexam.assistant.embedding;

/**
 * 向量服务调用异常，消息为面向用户的友好提示。
 */
public class EmbeddingException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public EmbeddingException(String message) {
        super(message);
    }
}
