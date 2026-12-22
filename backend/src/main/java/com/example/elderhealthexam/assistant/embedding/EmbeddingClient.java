package com.example.elderhealthexam.assistant.embedding;

import java.util.List;

/**
 * 向量服务客户端抽象。
 * <p>接口隔离后，后续可替换为其他向量服务实现，不影响 Agent 工具与 FAQ 检索逻辑。</p>
 */
public interface EmbeddingClient {

    /** 是否已配置 base-url / api-key / model */
    boolean isConfigured();

    /** 当前向量模型名称（未配置时可能为空字符串） */
    String model();

    /**
     * 批量生成向量。
     *
     * @param inputs 文本列表
     * @return 与 inputs 顺序一致的向量列表
     * @throws EmbeddingException 调用失败或返回数据异常
     */
    List<float[]> embed(List<String> inputs);
}
