package com.example.elderhealthexam.assistant.embedding;

import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 基于 RestClient 的 OpenAI 兼容 /embeddings 客户端。
 * <p>仅用于 FAQ 向量化；DeepSeek 官方 Chat Completions 不提供 Embeddings，需单独配置向量服务。</p>
 */
@Slf4j
@Component
public class OpenAiEmbeddingClient implements EmbeddingClient {

    private final AssistantProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public OpenAiEmbeddingClient(AssistantProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        Duration timeout = properties.getEmbedding() == null || properties.getEmbedding().getTimeout() == null
                ? Duration.ofSeconds(30) : properties.getEmbedding().getTimeout();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public boolean isConfigured() {
        AssistantProperties.Embedding embedding = properties.getEmbedding();
        return embedding != null
                && StringUtils.hasText(embedding.getBaseUrl())
                && StringUtils.hasText(embedding.getApiKey())
                && StringUtils.hasText(embedding.getModel());
    }

    @Override
    public String model() {
        AssistantProperties.Embedding embedding = properties.getEmbedding();
        return embedding == null || embedding.getModel() == null ? "" : embedding.getModel();
    }

    @Override
    public List<float[]> embed(List<String> inputs) {
        if (!isConfigured()) {
            throw new EmbeddingException("向量服务尚未配置，请联系管理员");
        }
        if (inputs == null || inputs.isEmpty()) {
            return new ArrayList<>();
        }
        AssistantProperties.Embedding embedding = properties.getEmbedding();
        String url = trimTrailingSlash(embedding.getBaseUrl()) + "/embeddings";

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", embedding.getModel());
        payload.put("input", inputs);

        for (int attempt = 0; attempt < 2; attempt++) {
            long start = System.currentTimeMillis();
            try {
                String body = restClient.post()
                        .uri(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .headers(headers -> headers.setBearerAuth(embedding.getApiKey()))
                        .body(payload)
                        .retrieve()
                        .body(String.class);
                List<float[]> vectors = parseResponse(body, inputs.size());
                log.info("Embedding 调用完成, model={}, count={}, dimension={}, latencyMs={}",
                        embedding.getModel(), vectors.size(),
                        vectors.isEmpty() ? 0 : vectors.get(0).length,
                        System.currentTimeMillis() - start);
                return vectors;
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                if (attempt == 0 && (status == 429 || status >= 500)) {
                    log.warn("Embedding 请求失败 status={}，准备重试一次", status);
                    continue;
                }
                log.warn("Embedding 请求失败 status={}", status);
                throw new EmbeddingException("向量服务暂时不可用，请稍后重试");
            } catch (ResourceAccessException e) {
                if (attempt == 0) {
                    log.warn("Embedding 请求超时或网络异常，准备重试一次");
                    continue;
                }
                log.warn("Embedding 请求超时或网络异常: {}", e.getClass().getSimpleName());
                throw new EmbeddingException("向量服务响应超时，请稍后重试");
            } catch (EmbeddingException e) {
                throw e;
            } catch (Exception e) {
                log.warn("Embedding 调用异常: {}", e.getClass().getSimpleName());
                throw new EmbeddingException("向量服务暂时不可用，请稍后重试");
            }
        }
        throw new EmbeddingException("向量服务暂时不可用，请稍后重试");
    }

    private List<float[]> parseResponse(String body, int expectedCount) {
        try {
            JsonNode root = objectMapper.readTree(body == null ? "{}" : body);
            JsonNode data = root.path("data");
            if (!data.isArray() || data.size() != expectedCount) {
                throw new EmbeddingException("向量服务返回数据数量异常，请稍后再试");
            }
            List<IndexedVector> indexed = new ArrayList<>();
            for (JsonNode item : data) {
                int index = item.path("index").asInt(-1);
                JsonNode embeddingNode = item.path("embedding");
                if (index < 0 || !embeddingNode.isArray() || embeddingNode.isEmpty()) {
                    throw new EmbeddingException("向量服务返回数据异常，请稍后再试");
                }
                float[] vector = new float[embeddingNode.size()];
                for (int i = 0; i < embeddingNode.size(); i++) {
                    vector[i] = (float) embeddingNode.get(i).asDouble();
                }
                indexed.add(new IndexedVector(index, vector));
            }
            indexed.sort(Comparator.comparingInt(IndexedVector::index));
            List<float[]> result = new ArrayList<>(expectedCount);
            int dimension = -1;
            for (int i = 0; i < indexed.size(); i++) {
                IndexedVector item = indexed.get(i);
                if (item.index() != i) {
                    throw new EmbeddingException("向量服务返回顺序异常，请稍后再试");
                }
                if (dimension < 0) {
                    dimension = item.vector().length;
                } else if (dimension != item.vector().length) {
                    throw new EmbeddingException("向量维度不一致，请检查向量模型配置");
                }
                result.add(item.vector());
            }
            return result;
        } catch (EmbeddingException e) {
            throw e;
        } catch (Exception e) {
            log.warn("解析 Embedding 响应失败: {}", e.getClass().getSimpleName());
            throw new EmbeddingException("向量服务返回内容异常，请稍后再试");
        }
    }

    private String trimTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private record IndexedVector(int index, float[] vector) {
    }
}
