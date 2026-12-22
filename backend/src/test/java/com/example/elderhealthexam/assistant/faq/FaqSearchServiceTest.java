package com.example.elderhealthexam.assistant.faq;

import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.example.elderhealthexam.assistant.embedding.EmbeddingClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * FaqSearchService 测试。
 */
class FaqSearchServiceTest {

    private EmbeddingClient embeddingClient;
    private FaqVectorStore vectorStore;
    private FaqSearchService service;

    @BeforeEach
    void setUp() {
        embeddingClient = mock(EmbeddingClient.class);
        vectorStore = mock(FaqVectorStore.class);
        service = new FaqSearchService(embeddingClient, vectorStore, new AssistantProperties());
    }

    @Test
    @DisplayName("问题为空时返回参数错误")
    void shouldRejectBlankQuestion() {
        assertThrows(Exception.class, () -> service.search(" "));
    }

    @Test
    @DisplayName("未配置向量服务时降级返回未启用结构")
    void shouldDegradeWhenEmbeddingNotConfigured() {
        when(embeddingClient.isConfigured()).thenReturn(false);
        Map<String, Object> result = service.search("如何预约");
        assertEquals(false, result.get("enabled"));
        assertEquals(false, result.get("matched"));
        assertTrue(String.valueOf(result.get("message")).contains("未启用"));
    }

    @Test
    @DisplayName("配置后命中 FAQ 返回紧凑命中列表")
    void shouldReturnHits() {
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.model()).thenReturn("m1");
        when(embeddingClient.embed(anyList())).thenReturn(List.of(new float[]{1f, 0f}));
        when(vectorStore.search(any(), anyInt(), anyDouble(), any()))
                .thenReturn(List.of(new FaqMatch(1L, "如何预约", "通过预约管理或助手", "如何预约\n通过预约管理或助手", 0.9)));

        Map<String, Object> result = service.search("怎么预约");
        assertEquals(true, result.get("enabled"));
        assertEquals(true, result.get("matched"));
        List<?> hits = (List<?>) result.get("hits");
        assertEquals(1, hits.size());
        Map<?, ?> hit = (Map<?, ?>) hits.get(0);
        assertEquals("如何预约", hit.get("question"));
        assertEquals(0.9, hit.get("score"));
    }

    @Test
    @DisplayName("没有匹配向量时返回明确的未命中结构")
    void shouldReturnNoMatch() {
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.model()).thenReturn("m1");
        when(embeddingClient.embed(anyList())).thenReturn(List.of(new float[]{1f, 0f}));
        when(vectorStore.search(any(), anyInt(), anyDouble(), any())).thenReturn(Collections.emptyList());

        Map<String, Object> result = service.search("没有的问题");
        assertEquals(true, result.get("enabled"));
        assertEquals(false, result.get("matched"));
        assertTrue(String.valueOf(result.get("message")).contains("未找到"));
    }
}
