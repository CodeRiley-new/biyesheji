package com.example.elderhealthexam.assistant.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * AI 助手配置。
 * <p>所有配置项都支持通过环境变量覆盖；Key 只从环境变量读取，不在配置文件中写默认值。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "assistant")
public class AssistantProperties {

    /** 是否启用助手功能 */
    private boolean enabled = true;

    /** LLM 相关配置 */
    private Llm llm = new Llm();

    /** Embedding 相关配置 */
    private Embedding embedding = new Embedding();

    /** FAQ 检索相关配置 */
    private Faq faq = new Faq();

    /** Agent 单轮最多循环步数 */
    private int maxSteps = 6;

    /** 单条用户消息最大字符数 */
    private int maxInputChars = 500;

    /** 每个用户每分钟最多请求次数 */
    private int rateLimitPerMinute = 10;

    /** 待确认令牌有效期 */
    private Duration confirmationTtl = Duration.ofMinutes(5);

    /**
     * OpenAI Chat Completions 兼容协议配置。
     */
    @Data
    public static class Llm {
        /** 接口地址，例如 https://api.deepseek.com/v1 */
        private String baseUrl = "";
        /** API Key，只能通过环境变量注入 */
        private String apiKey = "";
        /** 模型名称，例如 deepseek-chat / qwen-plus */
        private String model = "";
        /** 单次请求超时时间 */
        private Duration timeout = Duration.ofSeconds(60);
    }

    /**
     * OpenAI 兼容的 Embedding 服务配置。
     * <p>DeepSeek 官方不提供 Embeddings 接口，需要单独配置向量服务。</p>
     */
    @Data
    public static class Embedding {
        /** 向量服务地址，例如 https://api.siliconflow.cn/v1 */
        private String baseUrl = "";
        /** 向量服务 API Key */
        private String apiKey = "";
        /** 向量模型名称，例如 BAAI/bge-m3 */
        private String model = "";
        /** 单次请求超时时间 */
        private Duration timeout = Duration.ofSeconds(30);
    }

    /**
     * FAQ 向量检索配置。
     */
    @Data
    public static class Faq {
        /** 返回最多命中条数 */
        private int topK = 3;
        /** 最低相似度阈值 */
        private double minScore = 0.35;
        /** 索引时每批 embedding 文本数 */
        private int batchSize = 16;
    }
}
