package com.example.elderhealthexam.assistant.faq;

import java.util.List;

/**
 * FAQ 向量存储抽象。
 * <p>当前实现基于 MySQL 保存 JSON 向量并在 Java 侧计算余弦相似度，后续可替换为其他向量库。</p>
 */
public interface FaqVectorStore {

    /**
     * 用新向量整体替换旧向量（事务内删除旧数据并插入新数据）。
     */
    void replaceAll(List<FaqVectorRecord> records, String model);

    /**
     * 删除某条 FAQ 的所有向量。
     */
    void deleteByFaqId(Long faqId);

    /**
     * 按余弦相似度检索 FAQ。
     *
     * @param queryVector 查询向量
     * @param topK        最多返回条数
     * @param minScore    最低相似度
     * @param model       当前向量模型名，只检索该模型生成的向量
     */
    List<FaqMatch> search(float[] queryVector, int topK, double minScore, String model);
}
