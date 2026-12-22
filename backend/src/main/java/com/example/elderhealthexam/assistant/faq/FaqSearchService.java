package com.example.elderhealthexam.assistant.faq;

import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.example.elderhealthexam.assistant.embedding.EmbeddingClient;
import com.example.elderhealthexam.assistant.embedding.EmbeddingException;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * FAQ 语义检索服务。
 * <p>未配置向量服务、调用失败或没有匹配结果时返回结构化降级结果，不影响其他工具。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FaqSearchService {

    private final EmbeddingClient embeddingClient;
    private final FaqVectorStore vectorStore;
    private final AssistantProperties properties;

    /**
     * 检索 FAQ。
     *
     * @param question 用户问题
     * @return 结构化结果：enabled / matched / message / hits
     */
    public Map<String, Object> search(String question) {
        if (!StringUtils.hasText(question)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请输入要查询的问题");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        if (embeddingClient == null || !embeddingClient.isConfigured()
                || !StringUtils.hasText(embeddingClient.model())) {
            result.put("enabled", false);
            result.put("matched", false);
            result.put("message", "FAQ 知识库未启用（未配置向量服务）");
            result.put("hits", Collections.emptyList());
            return result;
        }
        String model = embeddingClient.model();
        float[] queryVector;
        try {
            List<float[]> vectors = embeddingClient.embed(List.of(question.trim()));
            if (vectors == null || vectors.isEmpty() || vectors.get(0) == null || vectors.get(0).length == 0) {
                result.put("enabled", true);
                result.put("matched", false);
                result.put("message", "FAQ 检索失败，请稍后再试");
                result.put("hits", Collections.emptyList());
                return result;
            }
            queryVector = vectors.get(0);
        } catch (EmbeddingException e) {
            log.warn("FAQ 检索生成向量失败: {}", e.getMessage());
            result.put("enabled", true);
            result.put("matched", false);
            result.put("message", e.getMessage() == null ? "FAQ 检索暂不可用，请稍后再试" : e.getMessage());
            result.put("hits", Collections.emptyList());
            return result;
        } catch (Exception e) {
            log.warn("FAQ 检索生成向量异常: {}", e.getClass().getSimpleName());
            result.put("enabled", true);
            result.put("matched", false);
            result.put("message", "FAQ 检索暂不可用，请稍后再试");
            result.put("hits", Collections.emptyList());
            return result;
        }

        int topK = Math.max(1, properties.getFaq().getTopK());
        double minScore = properties.getFaq().getMinScore();
        List<FaqMatch> matches;
        try {
            matches = vectorStore.search(queryVector, topK, minScore, model);
        } catch (Exception e) {
            log.warn("FAQ 向量检索异常: {}", e.getClass().getSimpleName());
            result.put("enabled", true);
            result.put("matched", false);
            result.put("message", "FAQ 检索暂不可用，请稍后再试");
            result.put("hits", Collections.emptyList());
            return result;
        }
        if (matches == null || matches.isEmpty()) {
            result.put("enabled", true);
            result.put("matched", false);
            result.put("message", "未找到相关 FAQ，请联系社区管理员");
            result.put("hits", Collections.emptyList());
            return result;
        }

        List<Map<String, Object>> hits = new ArrayList<>();
        for (FaqMatch match : matches) {
            Map<String, Object> hit = new LinkedHashMap<>();
            hit.put("question", match.question());
            hit.put("answer", match.answer());
            hit.put("score", BigDecimal.valueOf(match.score()).setScale(4, RoundingMode.HALF_UP).doubleValue());
            hits.add(hit);
        }
        result.put("enabled", true);
        result.put("matched", true);
        result.put("message", "已找到相关 FAQ");
        result.put("hits", hits);
        return result;
    }
}
