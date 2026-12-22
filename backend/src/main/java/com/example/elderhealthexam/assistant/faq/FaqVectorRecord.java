package com.example.elderhealthexam.assistant.faq;

/**
 * 待写入的 FAQ 向量记录。
 */
public record FaqVectorRecord(Long faqId, Integer chunkNo, String chunkText,
                              float[] embedding, String embeddingModel, int dimension) {
}
