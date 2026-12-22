package com.example.elderhealthexam.assistant.faq;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.example.elderhealthexam.assistant.entity.AiFaq;
import com.example.elderhealthexam.assistant.entity.AiFaqEmbedding;
import com.example.elderhealthexam.assistant.mapper.AiFaqEmbeddingMapper;
import com.example.elderhealthexam.assistant.mapper.AiFaqMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 基于 MySQL 的轻量 FAQ 向量检索测试。
 */
class MysqlFaqVectorStoreTest {

    private AiFaqEmbeddingMapper embeddingMapper;
    private AiFaqMapper faqMapper;
    private MysqlFaqVectorStore store;

    @BeforeEach
    void setUp() {
        embeddingMapper = mock(AiFaqEmbeddingMapper.class);
        faqMapper = mock(AiFaqMapper.class);
        store = new MysqlFaqVectorStore(embeddingMapper, faqMapper, new ObjectMapper());
    }

    @Test
    @DisplayName("余弦相似度计算正确")
    void shouldComputeCosine() {
        assertEquals(1.0, MysqlFaqVectorStore.cosine(new float[]{1, 0}, new float[]{1, 0}), 1e-6);
        assertEquals(0.0, MysqlFaqVectorStore.cosine(new float[]{1, 0}, new float[]{0, 1}), 1e-6);
        assertEquals(0.8, MysqlFaqVectorStore.cosine(new float[]{1, 0}, new float[]{0.8f, 0.6f}), 1e-6);
    }

    @Test
    @DisplayName("检索按相似度排序，过滤低分、停用、模型不匹配、维度不匹配、损坏和零向量")
    void shouldSearchAndFilter() {
        List<AiFaqEmbedding> embeddings = new ArrayList<>();
        embeddings.add(embedding(1L, "[1.0,0.0]", "m1", 2));
        embeddings.add(embedding(2L, "[0.8,0.6]", "m1", 2));
        embeddings.add(embedding(3L, "[0.6,0.8]", "m1", 2));
        embeddings.add(embedding(4L, "[1.0,0.0]", "m2", 2));
        embeddings.add(embedding(5L, "[1.0,0.0,0.0]", "m1", 3));
        embeddings.add(embedding(6L, "not-json", "m1", 2));
        embeddings.add(embedding(7L, "[0.0,0.0]", "m1", 2));
        embeddings.add(embedding(8L, "[1.0,0.0]", "m1", 2));
        when(embeddingMapper.selectList(any())).thenReturn(embeddings);

        List<AiFaq> faqs = new ArrayList<>();
        for (long i = 1; i <= 8; i++) {
            faqs.add(faq(i, "问题" + i, i == 8 ? 0 : 1));
        }
        when(faqMapper.selectBatchIds(any())).thenReturn(faqs);

        List<FaqMatch> matches = store.search(new float[]{1f, 0f}, 5, 0.7, "m1");

        assertEquals(2, matches.size());
        assertEquals(1L, matches.get(0).faqId());
        assertEquals(2L, matches.get(1).faqId());
        assertTrue(matches.get(0).score() >= matches.get(1).score());
        assertTrue(matches.stream().noneMatch(m -> m.faqId() == 8L), "停用的 FAQ 不应返回");
        assertTrue(matches.stream().noneMatch(m -> m.faqId() == 4L), "模型不匹配的向量不应返回");
    }

    @Test
    @DisplayName("替换当前模型向量时保留其他模型的向量记录")
    void shouldReplaceOnlyCurrentModelVectors() {
        List<AiFaqEmbedding> table = new ArrayList<>();
        AiFaqEmbedding oldA = embedding(1L, "[1.0,0.0]", "modelA", 2);
        oldA.setId(10L);
        AiFaqEmbedding oldB = embedding(2L, "[0.0,1.0]", "modelB", 2);
        oldB.setId(11L);
        table.add(oldA);
        table.add(oldB);

        when(embeddingMapper.delete(any())).thenAnswer(invocation -> {
            Wrapper<AiFaqEmbedding> wrapper = invocation.getArgument(0);
            if (wrapper.getSqlSegment() != null && wrapper.getSqlSegment().contains("embedding_model")) {
                table.removeIf(e -> "modelA".equals(e.getEmbeddingModel()));
            }
            return 1;
        });
        when(embeddingMapper.insert(any(AiFaqEmbedding.class))).thenAnswer(invocation -> {
            table.add(invocation.getArgument(0));
            return 1;
        });

        FaqVectorRecord newA = new FaqVectorRecord(1L, 0, "模型A新文本", new float[]{0f, 1f}, "modelA", 2);
        store.replaceAll(List.of(newA), "modelA");

        ArgumentCaptor<Wrapper<AiFaqEmbedding>> deleteCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(embeddingMapper).delete(deleteCaptor.capture());
        assertTrue(deleteCaptor.getValue().getSqlSegment().contains("embedding_model"),
                "删除条件必须包含 embedding_model，不能删除其他模型的向量");

        assertEquals(2, table.size());
        assertTrue(table.stream().anyMatch(e -> "modelB".equals(e.getEmbeddingModel())),
                "modelB 的旧向量应保留");
        assertTrue(table.stream().anyMatch(e -> "modelA".equals(e.getEmbeddingModel())
                        && "模型A新文本".equals(e.getChunkText())),
                "modelA 的向量应被新记录替换");
        assertTrue(table.stream().noneMatch(e -> "modelA".equals(e.getEmbeddingModel())
                        && "[1.0,0.0]".equals(e.getEmbedding())),
                "modelA 的旧向量应被删除");
    }

    @Test
    @DisplayName("FAQ 向量表唯一键包含 embedding_model，支持多模型向量共存")
    void faqVectorUniqueKeyShouldIncludeEmbeddingModel() throws Exception {
        String sql = readClasspathText("db/ai-faq.sql");
        assertTrue(sql.contains("UNIQUE KEY `uk_faq_chunk_model` (`faq_id`, `chunk_no`, `embedding_model`)"),
                "ai_faq_embedding 唯一键必须包含 embedding_model，否则切换模型重建索引会撞唯一键");
        assertTrue(!sql.contains("UNIQUE KEY `uk_faq_chunk` (`faq_id`, `chunk_no`)"),
                "不应继续使用不包含 embedding_model 的旧唯一键");

        String upgradeSql = readClasspathText("db/ai-faq-upgrade-unique-key.sql");
        assertTrue(upgradeSql.contains("DROP INDEX `uk_faq_chunk`"));
        assertTrue(upgradeSql.contains("ADD UNIQUE KEY `uk_faq_chunk_model` (`faq_id`, `chunk_no`, `embedding_model`)"));
    }

    private String readClasspathText(String location) throws Exception {
        ClassPathResource resource = new ClassPathResource(location);
        try (InputStream in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private AiFaqEmbedding embedding(Long faqId, String json, String model, int dimension) {
        AiFaqEmbedding embedding = new AiFaqEmbedding();
        embedding.setFaqId(faqId);
        embedding.setChunkNo(0);
        embedding.setChunkText("问题" + faqId + "\n答案");
        embedding.setEmbedding(json);
        embedding.setEmbeddingModel(model);
        embedding.setDimension(dimension);
        return embedding;
    }

    private AiFaq faq(Long id, String question, int enabled) {
        AiFaq faq = new AiFaq();
        faq.setId(id);
        faq.setQuestion(question);
        faq.setAnswer("答案" + id);
        faq.setEnabled(enabled);
        return faq;
    }
}
