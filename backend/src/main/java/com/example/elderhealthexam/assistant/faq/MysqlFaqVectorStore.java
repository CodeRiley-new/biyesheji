package com.example.elderhealthexam.assistant.faq;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.elderhealthexam.assistant.entity.AiFaq;
import com.example.elderhealthexam.assistant.entity.AiFaqEmbedding;
import com.example.elderhealthexam.assistant.mapper.AiFaqEmbeddingMapper;
import com.example.elderhealthexam.assistant.mapper.AiFaqMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 基于 MySQL 的轻量 FAQ 向量存储。
 * <p>向量以 JSON 浮点数组保存在 LONGTEXT 字段，检索时读取候选向量并在 Java 侧计算余弦相似度。
 * 这不是 MySQL 8 原生向量索引，也不依赖外部向量数据库，适合 FAQ 规模较小的场景。
 * {@link #replaceAll(List, String)} 替换的是「当前模型的全部向量」，不删除其他模型的向量记录。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MysqlFaqVectorStore implements FaqVectorStore {

    private final AiFaqEmbeddingMapper embeddingMapper;
    private final AiFaqMapper faqMapper;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void replaceAll(List<FaqVectorRecord> records, String model) {
        if (!StringUtils.hasText(model)) {
            throw new IllegalArgumentException("向量模型不能为空");
        }
        List<FaqVectorRecord> safeRecords = records == null ? Collections.emptyList() : records;
        int dimension = -1;
        for (FaqVectorRecord record : safeRecords) {
            if (record.faqId() == null || record.embedding() == null || record.embedding().length == 0) {
                throw new IllegalArgumentException("向量记录不完整");
            }
            if (dimension < 0) {
                dimension = record.embedding().length;
            } else if (dimension != record.embedding().length) {
                throw new IllegalArgumentException("向量维度不一致");
            }
        }
        // 只替换当前模型的全部向量，保留其他 embedding 模型的向量记录；
        // 同时使用带条件的删除，避免触发 MyBatis-Plus 的防全表删除拦截
        embeddingMapper.delete(Wrappers.<AiFaqEmbedding>lambdaQuery()
                .eq(AiFaqEmbedding::getEmbeddingModel, model)
                .gt(AiFaqEmbedding::getId, 0L));
        for (FaqVectorRecord record : safeRecords) {
            AiFaqEmbedding entity = new AiFaqEmbedding();
            entity.setFaqId(record.faqId());
            entity.setChunkNo(record.chunkNo() == null ? 0 : record.chunkNo());
            entity.setChunkText(record.chunkText());
            entity.setEmbedding(writeVector(record.embedding()));
            entity.setEmbeddingModel(model);
            entity.setDimension(record.embedding().length);
            embeddingMapper.insert(entity);
        }
        log.info("FAQ 向量索引已替换, model={}, count={}", model, safeRecords.size());
    }

    @Override
    public void deleteByFaqId(Long faqId) {
        if (faqId == null) {
            return;
        }
        embeddingMapper.delete(Wrappers.<AiFaqEmbedding>lambdaQuery().eq(AiFaqEmbedding::getFaqId, faqId));
    }

    @Override
    public List<FaqMatch> search(float[] queryVector, int topK, double minScore, String model) {
        if (queryVector == null || queryVector.length == 0 || !StringUtils.hasText(model) || topK <= 0) {
            return Collections.emptyList();
        }
        List<AiFaqEmbedding> embeddings = embeddingMapper.selectList(Wrappers.<AiFaqEmbedding>lambdaQuery()
                .eq(AiFaqEmbedding::getEmbeddingModel, model)
                .orderByAsc(AiFaqEmbedding::getId));
        if (embeddings == null || embeddings.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> faqIds = new HashSet<>();
        for (AiFaqEmbedding embedding : embeddings) {
            if (embedding != null && embedding.getFaqId() != null) {
                faqIds.add(embedding.getFaqId());
            }
        }
        Map<Long, AiFaq> faqById = new LinkedHashMap<>();
        if (!faqIds.isEmpty()) {
            List<AiFaq> faqs = faqMapper.selectBatchIds(faqIds);
            if (faqs != null) {
                for (AiFaq faq : faqs) {
                    if (faq != null && faq.getId() != null) {
                        faqById.put(faq.getId(), faq);
                    }
                }
            }
        }

        List<FaqMatch> matches = new ArrayList<>();
        for (AiFaqEmbedding embedding : embeddings) {
            if (embedding == null) {
                continue;
            }
            // 显式再次校验模型，避免查询条件被绕过
            if (!Objects.equals(model, embedding.getEmbeddingModel())) {
                continue;
            }
            if (embedding.getDimension() == null || embedding.getDimension() != queryVector.length) {
                log.warn("FAQ 向量维度不一致，已跳过, faqId={}, storedDimension={}, queryDimension={}",
                        embedding.getFaqId(), embedding.getDimension(), queryVector.length);
                continue;
            }
            AiFaq faq = faqById.get(embedding.getFaqId());
            if (faq == null || faq.getEnabled() == null || faq.getEnabled() != 1) {
                continue;
            }
            float[] vector = parseVector(embedding.getEmbedding(), embedding.getFaqId());
            if (vector == null || vector.length != queryVector.length) {
                continue;
            }
            if (norm(vector) == 0 || norm(queryVector) == 0) {
                log.warn("FAQ 向量为零向量，已跳过, faqId={}", embedding.getFaqId());
                continue;
            }
            double score = cosine(queryVector, vector);
            if (!Double.isFinite(score) || score < minScore) {
                continue;
            }
            String chunkText = embedding.getChunkText();
            matches.add(new FaqMatch(faq.getId(), faq.getQuestion(), faq.getAnswer(), chunkText, score));
        }
        matches.sort(Comparator.comparingDouble(FaqMatch::score).reversed());
        if (matches.size() > topK) {
            return new ArrayList<>(matches.subList(0, topK));
        }
        return matches;
    }

    /**
     * 余弦相似度。零向量返回 0，由调用方提前跳过。
     */
    public static double cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) {
            return 0D;
        }
        double dot = 0D;
        double normA = 0D;
        double normB = 0D;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0D || normB == 0D) {
            return 0D;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    private static double norm(float[] vector) {
        double sum = 0D;
        for (float value : vector) {
            sum += value * value;
        }
        return Math.sqrt(sum);
    }

    private String writeVector(float[] vector) {
        try {
            return objectMapper.writeValueAsString(vector);
        } catch (Exception e) {
            throw new IllegalArgumentException("向量序列化失败");
        }
    }

    private float[] parseVector(String json, Long faqId) {
        if (!StringUtils.hasText(json)) {
            log.warn("FAQ 向量为空，已跳过, faqId={}", faqId);
            return null;
        }
        try {
            float[] vector = objectMapper.readValue(json, float[].class);
            if (vector == null || vector.length == 0) {
                log.warn("FAQ 向量为空数组，已跳过, faqId={}", faqId);
                return null;
            }
            return vector;
        } catch (Exception e) {
            log.warn("FAQ 向量 JSON 损坏，已跳过, faqId={}", faqId);
            return null;
        }
    }
}
