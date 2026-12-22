package com.example.elderhealthexam.assistant.faq;

/**
 * FAQ 向量检索命中结果。
 */
public record FaqMatch(Long faqId, String question, String answer, String chunkText, double score) {
}
