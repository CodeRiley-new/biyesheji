package com.example.elderhealthexam.assistant.faq;

import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.example.elderhealthexam.assistant.embedding.EmbeddingClient;
import com.example.elderhealthexam.assistant.embedding.EmbeddingException;
import com.example.elderhealthexam.assistant.entity.AiFaq;
import com.example.elderhealthexam.assistant.mapper.AiFaqEmbeddingMapper;
import com.example.elderhealthexam.assistant.mapper.AiFaqMapper;
import com.example.elderhealthexam.common.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FAQ 管理与索引重建测试。
 */
class FaqAdminServiceTest {

    private AiFaqMapper faqMapper;
    private AiFaqEmbeddingMapper embeddingMapper;
    private EmbeddingClient embeddingClient;
    private FaqVectorStore vectorStore;
    private FaqAdminService service;

    @BeforeEach
    void setUp() {
        faqMapper = mock(AiFaqMapper.class);
        embeddingMapper = mock(AiFaqEmbeddingMapper.class);
        embeddingClient = mock(EmbeddingClient.class);
        vectorStore = mock(FaqVectorStore.class);
        AssistantProperties properties = new AssistantProperties();
        properties.getFaq().setBatchSize(2);
        service = new FaqAdminService(faqMapper, embeddingMapper, embeddingClient, vectorStore, properties);
    }

    private List<AiFaq> faqs(int count) {
        List<AiFaq> list = new ArrayList<>();
        for (long i = 1; i <= count; i++) {
            AiFaq faq = new AiFaq();
            faq.setId(i);
            faq.setQuestion("问题" + i);
            faq.setAnswer("答案" + i);
            faq.setEnabled(1);
            list.add(faq);
        }
        return list;
    }

    private List<float[]> vectors(int count) {
        List<float[]> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(new float[]{1f, 0f});
        }
        return list;
    }

    @Test
    @DisplayName("重建索引按 batch-size 分批生成向量，全部成功后整体替换")
    void shouldReindexInBatches() {
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.model()).thenReturn("m1");
        when(faqMapper.selectList(any())).thenReturn(faqs(3));
        when(embeddingClient.embed(anyList())).thenAnswer(invocation -> {
            List<?> texts = invocation.getArgument(0);
            return vectors(texts.size());
        });

        Map<String, Object> result = service.reindex();

        assertEquals(true, result.get("success"));
        assertEquals(3, result.get("total"));
        assertEquals(3, result.get("successCount"));
        assertEquals(0, result.get("failedCount"));
        assertEquals("m1", result.get("model"));
        verify(embeddingClient, times(2)).embed(anyList());
        verify(vectorStore).replaceAll(anyList(), eq("m1"));
    }

    @Test
    @DisplayName("向量服务失败时保留旧索引并返回失败数量")
    void shouldKeepOldIndexWhenEmbeddingFails() {
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.model()).thenReturn("m1");
        when(faqMapper.selectList(any())).thenReturn(faqs(3));
        when(embeddingClient.embed(anyList())).thenThrow(new EmbeddingException("向量服务暂时不可用，请稍后重试"));

        Map<String, Object> result = service.reindex();

        assertEquals(false, result.get("success"));
        assertEquals(3, result.get("total"));
        assertEquals(0, result.get("successCount"));
        assertEquals(3, result.get("failedCount"));
        assertTrue(String.valueOf(result.get("message")).contains("暂时不可用"));
        verify(vectorStore, never()).replaceAll(any(), any());
    }

    @Test
    @DisplayName("未配置向量服务时重建索引返回明确错误")
    void shouldRejectReindexWhenNotConfigured() {
        when(embeddingClient.isConfigured()).thenReturn(false);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.reindex());
        assertTrue(ex.getMessage().contains("尚未配置"));
    }
}
