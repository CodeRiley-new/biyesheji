package com.example.elderhealthexam.assistant.faq;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.example.elderhealthexam.assistant.dto.FaqDTO;
import com.example.elderhealthexam.assistant.dto.FaqQuery;
import com.example.elderhealthexam.assistant.embedding.EmbeddingClient;
import com.example.elderhealthexam.assistant.embedding.EmbeddingException;
import com.example.elderhealthexam.assistant.entity.AiFaq;
import com.example.elderhealthexam.assistant.entity.AiFaqEmbedding;
import com.example.elderhealthexam.assistant.mapper.AiFaqEmbeddingMapper;
import com.example.elderhealthexam.assistant.mapper.AiFaqMapper;
import com.example.elderhealthexam.assistant.vo.FaqVO;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * FAQ 管理与向量索引重建服务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FaqAdminService {

    private final AiFaqMapper faqMapper;
    private final AiFaqEmbeddingMapper embeddingMapper;
    private final EmbeddingClient embeddingClient;
    private final FaqVectorStore vectorStore;
    private final AssistantProperties properties;

    /**
     * 分页查询 FAQ，并标记是否已按当前向量模型建立索引。
     */
    public Page<FaqVO> page(FaqQuery query) {
        var wrapper = Wrappers.<AiFaq>lambdaQuery()
                .eq(StringUtils.hasText(query.getCategory()), AiFaq::getCategory, query.getCategory())
                .eq(query.getEnabled() != null, AiFaq::getEnabled, query.getEnabled())
                .orderByDesc(AiFaq::getId);
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(AiFaq::getQuestion, kw).or().like(AiFaq::getAnswer, kw));
        }
        Page<AiFaq> entityPage = faqMapper.selectPage(new Page<>(query.getCurrent(), query.getSize()), wrapper);
        Page<FaqVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        List<AiFaq> records = entityPage.getRecords();
        if (records == null || records.isEmpty()) {
            voPage.setRecords(Collections.emptyList());
            return voPage;
        }

        Set<Long> indexedIds = new HashSet<>();
        String model = embeddingClient.model();
        if (embeddingClient.isConfigured() && StringUtils.hasText(model)) {
            List<Long> faqIds = records.stream().map(AiFaq::getId).toList();
            List<AiFaqEmbedding> embeddings = embeddingMapper.selectList(Wrappers.<AiFaqEmbedding>lambdaQuery()
                    .select(AiFaqEmbedding::getFaqId)
                    .eq(AiFaqEmbedding::getEmbeddingModel, model)
                    .in(AiFaqEmbedding::getFaqId, faqIds));
            if (embeddings != null) {
                for (AiFaqEmbedding embedding : embeddings) {
                    if (embedding != null && embedding.getFaqId() != null) {
                        indexedIds.add(embedding.getFaqId());
                    }
                }
            }
        }

        List<FaqVO> voList = new ArrayList<>();
        for (AiFaq faq : records) {
            FaqVO vo = new FaqVO();
            vo.setId(faq.getId());
            vo.setQuestion(faq.getQuestion());
            vo.setAnswer(faq.getAnswer());
            vo.setCategory(faq.getCategory());
            vo.setEnabled(faq.getEnabled());
            vo.setIndexed(indexedIds.contains(faq.getId()));
            vo.setCreateTime(faq.getCreateTime());
            vo.setUpdateTime(faq.getUpdateTime());
            voList.add(vo);
        }
        voPage.setRecords(voList);
        return voPage;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(FaqDTO dto) {
        validate(dto);
        AiFaq faq = new AiFaq();
        faq.setQuestion(dto.getQuestion().trim());
        faq.setAnswer(dto.getAnswer().trim());
        faq.setCategory(StringUtils.hasText(dto.getCategory()) ? dto.getCategory().trim() : "通用");
        faq.setEnabled(dto.getEnabled() == null ? 1 : dto.getEnabled());
        faq.setDeleted(0);
        faqMapper.insert(faq);
        // 新 FAQ 尚无向量，页面会显示未索引，由管理员点击重建索引后生效
        vectorStore.deleteByFaqId(faq.getId());
        log.info("新增 FAQ, id={}, category={}", faq.getId(), faq.getCategory());
        return faq.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, FaqDTO dto) {
        AiFaq existing = faqMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "FAQ 不存在");
        }
        validate(dto);
        AiFaq update = new AiFaq();
        update.setId(id);
        update.setQuestion(dto.getQuestion().trim());
        update.setAnswer(dto.getAnswer().trim());
        update.setCategory(StringUtils.hasText(dto.getCategory()) ? dto.getCategory().trim() : existing.getCategory());
        update.setEnabled(dto.getEnabled() == null ? existing.getEnabled() : dto.getEnabled());
        faqMapper.updateById(update);
        // 内容变化后旧向量失效，先删除，等待重建索引
        vectorStore.deleteByFaqId(id);
        log.info("修改 FAQ, id={}", id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        AiFaq existing = faqMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "FAQ 不存在");
        }
        faqMapper.deleteById(id);
        vectorStore.deleteByFaqId(id);
        log.info("删除 FAQ, id={}", id);
    }

    /**
     * 重建全部启用 FAQ 的向量索引。
     * <p>所有批次的 embedding 都成功后才替换旧索引；任一批次失败则保留旧索引并返回失败数量。</p>
     */
    public Map<String, Object> reindex() {
        if (embeddingClient == null || !embeddingClient.isConfigured()
                || !StringUtils.hasText(embeddingClient.model())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "向量服务尚未配置，请先配置 ASSISTANT_EMBEDDING_BASE_URL、ASSISTANT_EMBEDDING_API_KEY、ASSISTANT_EMBEDDING_MODEL");
        }
        String model = embeddingClient.model();
        List<AiFaq> faqs = faqMapper.selectList(Wrappers.<AiFaq>lambdaQuery()
                .eq(AiFaq::getEnabled, 1)
                .orderByAsc(AiFaq::getId));
        int total = faqs == null ? 0 : faqs.size();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("model", model);
        result.put("total", total);
        if (total == 0) {
            result.put("success", true);
            result.put("successCount", 0);
            result.put("failedCount", 0);
            result.put("message", "没有启用中的 FAQ，无需重建索引");
            return result;
        }

        int batchSize = Math.max(1, properties.getFaq().getBatchSize());
        List<FaqVectorRecord> records = new ArrayList<>();
        try {
            for (int start = 0; start < faqs.size(); start += batchSize) {
                int end = Math.min(start + batchSize, faqs.size());
                List<AiFaq> batch = faqs.subList(start, end);
                List<String> texts = new ArrayList<>();
                for (AiFaq faq : batch) {
                    texts.add(buildEmbeddingText(faq));
                }
                List<float[]> vectors = embeddingClient.embed(texts);
                if (vectors == null || vectors.size() != batch.size()) {
                    throw new EmbeddingException("向量服务返回数量异常，请稍后再试");
                }
                for (int i = 0; i < batch.size(); i++) {
                    AiFaq faq = batch.get(i);
                    float[] vector = vectors.get(i);
                    if (vector == null || vector.length == 0) {
                        throw new EmbeddingException("向量服务返回空向量，请稍后再试");
                    }
                    records.add(new FaqVectorRecord(faq.getId(), 0, texts.get(i), vector, model, vector.length));
                }
            }
            // 全部 embedding 成功后一次性替换，失败则保留旧索引
            vectorStore.replaceAll(records, model);
            result.put("success", true);
            result.put("successCount", total);
            result.put("failedCount", 0);
            result.put("message", "重建索引成功");
            log.info("FAQ 重建索引成功, model={}, total={}", model, total);
            return result;
        } catch (EmbeddingException e) {
            log.warn("FAQ 重建索引失败，旧索引保持不变: {}", e.getMessage());
            result.put("success", false);
            result.put("successCount", 0);
            result.put("failedCount", total);
            result.put("message", e.getMessage() == null ? "重建索引失败，请稍后重试" : e.getMessage());
            return result;
        } catch (Exception e) {
            log.error("FAQ 重建索引异常，旧索引保持不变: {}", e.getClass().getSimpleName());
            result.put("success", false);
            result.put("successCount", 0);
            result.put("failedCount", total);
            result.put("message", "重建索引失败，请稍后重试");
            return result;
        }
    }

    private String buildEmbeddingText(AiFaq faq) {
        String question = faq.getQuestion() == null ? "" : faq.getQuestion().trim();
        String answer = faq.getAnswer() == null ? "" : faq.getAnswer().trim();
        return question + "\n" + answer;
    }

    private void validate(FaqDTO dto) {
        if (dto == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "FAQ 参数不能为空");
        }
        if (!StringUtils.hasText(dto.getQuestion())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "问题不能为空");
        }
        if (!StringUtils.hasText(dto.getAnswer())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "答案不能为空");
        }
        if (dto.getQuestion().trim().length() > 500) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "问题不能超过 500 字");
        }
        if (dto.getCategory() != null && dto.getCategory().trim().length() > 64) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "分类不能超过 64 字");
        }
        if (dto.getEnabled() != null && dto.getEnabled() != 0 && dto.getEnabled() != 1) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "启用状态只能是 0 或 1");
        }
    }
}
