package com.example.elderhealthexam.assistant.agent;

import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 基于 RestClient 的 OpenAI Chat Completions 兼容客户端。
 * <p>不引入 Spring AI / LangChain4j，只依赖 Spring 自带的 RestClient + Jackson。</p>
 */
@Slf4j
@Component
public class OpenAiLlmClient implements LlmClient {

    private final AssistantProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public OpenAiLlmClient(AssistantProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;

        Duration timeout = properties.getLlm() == null || properties.getLlm().getTimeout() == null
                ? Duration.ofSeconds(60) : properties.getLlm().getTimeout();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public boolean isConfigured() {
        AssistantProperties.Llm llm = properties.getLlm();
        return llm != null
                && StringUtils.hasText(llm.getBaseUrl())
                && StringUtils.hasText(llm.getApiKey())
                && StringUtils.hasText(llm.getModel());
    }

    @Override
    public LlmResponse chat(List<Map<String, Object>> messages, List<Map<String, Object>> tools) {
        if (!isConfigured()) {
            throw new LlmException("AI 服务尚未配置，请联系管理员");
        }
        AssistantProperties.Llm llm = properties.getLlm();
        String url = trimTrailingSlash(llm.getBaseUrl()) + "/chat/completions";

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", llm.getModel());
        payload.put("messages", messages);
        if (tools != null && !tools.isEmpty()) {
            payload.put("tools", tools);
            payload.put("tool_choice", "auto");
        }
        payload.put("temperature", 0.2);
        payload.put("stream", false);

        // 429 / 5xx 允许有限重试一次；其他异常直接转友好提示
        for (int attempt = 0; attempt < 2; attempt++) {
            long start = System.currentTimeMillis();
            try {
                String body = restClient.post()
                        .uri(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .headers(headers -> headers.setBearerAuth(llm.getApiKey()))
                        .body(payload)
                        .retrieve()
                        .body(String.class);
                long latency = System.currentTimeMillis() - start;
                LlmResponse response = parseResponse(body, latency);
                log.info("LLM 调用完成, model={}, latencyMs={}, promptTokens={}, completionTokens={}, totalTokens={}",
                        llm.getModel(), latency, response.getPromptTokens(),
                        response.getCompletionTokens(), response.getTotalTokens());
                return response;
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                boolean retryable = status == 429 || status >= 500;
                if (attempt == 0 && retryable) {
                    log.warn("LLM 请求失败 status={}，准备重试一次", status);
                    continue;
                }
                log.warn("LLM 请求失败 status={}", status);
                throw new LlmException("助手暂时不可用，请稍后再试");
            } catch (ResourceAccessException e) {
                if (attempt == 0) {
                    log.warn("LLM 请求超时或网络异常，准备重试一次");
                    continue;
                }
                log.warn("LLM 请求超时或网络异常: {}", e.getClass().getSimpleName());
                throw new LlmException("助手响应超时，请稍后再试");
            } catch (LlmException e) {
                throw e;
            } catch (Exception e) {
                log.warn("LLM 调用异常: {}", e.getClass().getSimpleName());
                throw new LlmException("助手暂时不可用，请稍后再试");
            }
        }
        throw new LlmException("助手暂时不可用，请稍后再试");
    }

    /**
     * 解析 choices[0].message 中的 content 与 tool_calls。
     */
    private LlmResponse parseResponse(String body, long latencyMs) {
        try {
            JsonNode root = objectMapper.readTree(body == null ? "{}" : body);
            JsonNode message = root.path("choices").path(0).path("message");

            String content = null;
            JsonNode contentNode = message.path("content");
            if (!contentNode.isMissingNode() && !contentNode.isNull()) {
                content = contentNode.asText();
            }

            List<LlmResponse.ToolCall> toolCalls = new ArrayList<>();
            JsonNode toolCallsNode = message.path("tool_calls");
            if (toolCallsNode.isArray()) {
                for (JsonNode node : toolCallsNode) {
                    String id = node.path("id").asText();
                    String name = node.path("function").path("name").asText();
                    String arguments = node.path("function").path("arguments").asText();
                    toolCalls.add(new LlmResponse.ToolCall(id, name, arguments));
                }
            }

            JsonNode usage = root.path("usage");
            Integer promptTokens = usage.has("prompt_tokens") ? usage.path("prompt_tokens").asInt() : null;
            Integer completionTokens = usage.has("completion_tokens") ? usage.path("completion_tokens").asInt() : null;
            Integer totalTokens = usage.has("total_tokens") ? usage.path("total_tokens").asInt() : null;

            return LlmResponse.builder()
                    .content(content)
                    .toolCalls(toolCalls)
                    .promptTokens(promptTokens)
                    .completionTokens(completionTokens)
                    .totalTokens(totalTokens)
                    .latencyMs(latencyMs)
                    .build();
        } catch (Exception e) {
            log.warn("解析 LLM 响应失败: {}", e.getClass().getSimpleName());
            throw new LlmException("助手返回内容异常，请稍后再试");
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
}
