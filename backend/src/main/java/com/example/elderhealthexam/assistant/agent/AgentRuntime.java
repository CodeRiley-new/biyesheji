package com.example.elderhealthexam.assistant.agent;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.example.elderhealthexam.assistant.entity.AiConversation;
import com.example.elderhealthexam.assistant.entity.AiMessage;
import com.example.elderhealthexam.assistant.entity.AiToolCall;
import com.example.elderhealthexam.assistant.mapper.AiConversationMapper;
import com.example.elderhealthexam.assistant.mapper.AiMessageMapper;
import com.example.elderhealthexam.assistant.mapper.AiToolCallMapper;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Agent 运行时：手写 OpenAI tool-calling 循环。
 *
 * <p>流程：角色化系统提示词 → 最近完整轮次历史 → 本轮用户消息 → 最多 maxSteps 轮
 * LLM 调用与工具执行 → 最终文本（或达到上限时返回兜底文案）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentRuntime {

    /** 达到最大步数仍无最终答案时的兜底文案 */
    public static final String FALLBACK_ANSWER = "我暂时无法确定，请换一种说法或联系社区管理员";

    /** 最多保留的历史完整轮次数 */
    private static final int MAX_HISTORY_TURNS = 10;
    /** 历史消息总数硬上限 */
    private static final int MAX_HISTORY_MESSAGES = 60;
    /** 从数据库读取的最大候选消息条数（用于拼出最近完整轮次） */
    private static final int HISTORY_FETCH_LIMIT = 200;

    private final LlmClient llmClient;
    private final ToolRegistry toolRegistry;
    private final PromptBuilder promptBuilder;
    private final AssistantProperties properties;
    private final AiConversationMapper conversationMapper;
    private final AiMessageMapper messageMapper;
    private final AiToolCallMapper toolCallMapper;
    private final ObjectMapper objectMapper;

    /**
     * 执行一轮对话。
     *
     * @param userId         当前登录用户 ID（由控制器从 SecurityContext 获取）
     * @param displayName    当前登录用户显示名（真实姓名，取不到时回退用户名）
     * @param role           当前登录用户角色
     * @param conversationId 会话 ID，可为 null 表示新建会话
     * @param message        用户消息
     * @param sink           事件输出通道（SSE）
     * @return 会话 ID 与最终消息 ID
     */
    public ChatResult chat(Long userId, String displayName, String role,
                           Long conversationId, String message, AgentEventSink sink) {
        if (!llmClient.isConfigured()) {
            throw new LlmException("AI 服务尚未配置，请联系管理员");
        }

        // 1. 解析 / 创建会话，并校验归属
        AiConversation conversation = resolveConversation(userId, conversationId, message);
        Long convId = conversation.getId();

        // 2. 加载最近完整轮次历史（不含 system，按 id 升序，保留 tool_calls 与 tool 结果的配对）
        List<AiMessage> history = loadRecentHistory(convId);

        // 3. 持久化本轮用户消息（在加载历史之后，避免本轮消息重复进入历史）
        AiMessage userMessage = new AiMessage();
        userMessage.setConversationId(convId);
        userMessage.setRole("user");
        userMessage.setContent(message);
        userMessage.setDeleted(0);
        messageMapper.insert(userMessage);

        // 4. 组装本次发送给模型的消息
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(systemMessage(promptBuilder.build(role, displayName)));
        for (AiMessage item : history) {
            messages.add(toOpenAiMessage(item));
        }
        messages.add(simpleMessage("user", message));

        // 只把当前角色可用的工具定义传给模型
        List<Map<String, Object>> toolDefinitions = toolRegistry.definitions(role);
        String traceId = UUID.randomUUID().toString().replace("-", "");

        // 5. tool-calling 循环
        int maxSteps = Math.max(1, properties.getMaxSteps());
        for (int step = 0; step < maxSteps; step++) {
            LlmResponse response;
            try {
                response = llmClient.chat(messages, toolDefinitions);
            } catch (LlmException e) {
                log.warn("LLM 调用失败, conversationId={}, traceId={}, message={}", convId, traceId, e.getMessage());
                sink.emit("error", errorData(e.getMessage() == null ? "助手暂时不可用，请稍后再试" : e.getMessage()));
                return new ChatResult(convId, null);
            } catch (Exception e) {
                log.error("LLM 调用异常, conversationId={}, traceId={}", convId, traceId, e);
                sink.emit("error", errorData("助手暂时不可用，请稍后再试"));
                return new ChatResult(convId, null);
            }

            List<LlmResponse.ToolCall> toolCalls = response.getToolCalls();
            if (toolCalls == null || toolCalls.isEmpty()) {
                // 普通文本：作为最终答案
                String content = StringUtils.hasText(response.getContent())
                        ? response.getContent() : FALLBACK_ANSWER;
                Long messageId = persistAssistantMessage(convId, content, null);
                sink.emit("delta", Map.of("content", content));
                sink.emit("done", doneData(convId, messageId));
                return new ChatResult(convId, messageId);
            }

            // 追加 assistant 的 tool_calls 消息（按 OpenAI 协议）
            List<Map<String, Object>> toolCallsPayload = new ArrayList<>();
            for (LlmResponse.ToolCall call : toolCalls) {
                Map<String, Object> function = new LinkedHashMap<>();
                function.put("name", call.getName());
                function.put("arguments", call.getArguments() == null ? "{}" : call.getArguments());

                Map<String, Object> callMap = new LinkedHashMap<>();
                callMap.put("id", call.getId());
                callMap.put("type", "function");
                callMap.put("function", function);
                toolCallsPayload.add(callMap);
            }
            String toolCallsJson = safeWrite(toolCallsPayload);

            Map<String, Object> assistantMessage = new LinkedHashMap<>();
            assistantMessage.put("role", "assistant");
            if (StringUtils.hasText(response.getContent())) {
                assistantMessage.put("content", response.getContent());
            }
            assistantMessage.put("tool_calls", toolCallsPayload);
            messages.add(assistantMessage);

            // 落库 assistant 的 tool_calls 消息
            persistAssistantMessage(convId, response.getContent(), toolCallsJson);

            // 逐个执行工具
            for (LlmResponse.ToolCall call : toolCalls) {
                ToolContext context = new ToolContext();
                context.setUserId(userId);
                context.setUsername(displayName);
                context.setRole(role);
                context.setConversationId(convId);
                context.setTraceId(traceId);
                context.setEventSink(sink);

                Map<String, Object> envelope = executeToolCall(call, context, convId, traceId, sink);
                String resultJson = safeWrite(envelope);

                // 追加 tool 结果消息（按 OpenAI 协议）
                Map<String, Object> toolMessage = new LinkedHashMap<>();
                toolMessage.put("role", "tool");
                toolMessage.put("tool_call_id", call.getId());
                toolMessage.put("content", resultJson);
                messages.add(toolMessage);

                // 落库 tool 消息
                AiMessage toolMsg = new AiMessage();
                toolMsg.setConversationId(convId);
                toolMsg.setRole("tool");
                toolMsg.setContent(resultJson);
                toolMsg.setToolCallId(call.getId());
                toolMsg.setName(call.getName());
                toolMsg.setDeleted(0);
                messageMapper.insert(toolMsg);

                // prepare 系列工具成功时向端侧推送确认卡片事件（含 action 与 title）
                if (Boolean.TRUE.equals(envelope.get("success"))
                        && envelope.get("data") instanceof Map<?, ?> data
                        && data.get("confirmationId") != null
                        && data.get("action") != null) {
                    Map<String, Object> confirmation = new LinkedHashMap<>();
                    confirmation.put("confirmationId", data.get("confirmationId"));
                    confirmation.put("action", data.get("action"));
                    confirmation.put("title", data.get("title"));
                    confirmation.put("summary", data.get("summary"));
                    confirmation.put("expiresAt", data.get("expiresAt"));
                    sink.emit("confirmation", confirmation);
                }
            }
        }

        // 6. 达到最大步数仍无最终答案：返回兜底文案
        Long messageId = persistAssistantMessage(convId, FALLBACK_ANSWER, null);
        sink.emit("delta", Map.of("content", FALLBACK_ANSWER));
        sink.emit("done", doneData(convId, messageId));
        return new ChatResult(convId, messageId);
    }

    /**
     * 执行单个工具调用：工具名与角色白名单校验、参数解析、事件、审计。
     *
     * @return 结构化结果 {@code {success, data}} 或 {@code {success:false, error}}
     */
    private Map<String, Object> executeToolCall(LlmResponse.ToolCall call, ToolContext context,
                                                Long convId, String traceId, AgentEventSink sink) {
        long start = System.currentTimeMillis();
        String argsSummary = summarize(call.getArguments(), 2000);
        boolean success = false;
        Object resultData = null;
        String errorMessage = null;

        // 校验工具存在且当前角色允许调用
        Tool tool = toolRegistry.get(call.getName(), context.getRole());
        if (tool == null) {
            errorMessage = "该工具当前不可用或当前账号无权调用";
        } else {
            // 工具开始事件
            Map<String, Object> startData = new LinkedHashMap<>();
            startData.put("name", call.getName());
            startData.put("status", "start");
            startData.put("label", tool.label());
            sink.emit("tool", startData);

            Map<String, Object> args = parseArguments(call.getArguments());
            if (args == null) {
                errorMessage = "工具参数格式不正确";
            } else {
                try {
                    resultData = tool.execute(context, args);
                    success = true;
                } catch (BusinessException e) {
                    errorMessage = StringUtils.hasText(e.getMessage()) ? e.getMessage() : "工具执行失败，请稍后重试";
                } catch (Exception e) {
                    log.warn("工具执行异常, name={}, traceId={}, error={}", call.getName(), traceId,
                            e.getClass().getSimpleName());
                    errorMessage = "工具执行失败，请稍后重试";
                }
            }

            // 工具结束事件
            Map<String, Object> endData = new LinkedHashMap<>();
            endData.put("name", call.getName());
            endData.put("status", "end");
            endData.put("label", tool.endLabel());
            endData.put("success", success);
            sink.emit("tool", endData);
        }

        long latency = System.currentTimeMillis() - start;

        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("success", success);
        if (success) {
            envelope.put("data", resultData);
        } else {
            envelope.put("error", errorMessage == null ? "工具执行失败，请稍后重试" : errorMessage);
        }

        // 写审计表 ai_tool_call（失败不影响主流程）
        try {
            AiToolCall audit = new AiToolCall();
            audit.setConversationId(convId);
            audit.setTraceId(traceId);
            audit.setToolName(call.getName());
            audit.setArguments(argsSummary);
            audit.setResultSummary(summarize(safeWrite(envelope), 2000));
            audit.setSuccess(success ? 1 : 0);
            audit.setLatencyMs(latency);
            audit.setDeleted(0);
            toolCallMapper.insert(audit);
        } catch (Exception e) {
            log.warn("写入工具调用审计失败, tool={}, traceId={}", call.getName(), traceId);
        }
        return envelope;
    }

    private AiConversation resolveConversation(Long userId, Long conversationId, String message) {
        if (conversationId != null) {
            AiConversation conversation = conversationMapper.selectById(conversationId);
            if (conversation == null || !Objects.equals(conversation.getUserId(), userId)) {
                throw new BusinessException(ResultCode.FORBIDDEN, "无权访问该会话");
            }
            return conversation;
        }
        AiConversation conversation = new AiConversation();
        conversation.setUserId(userId);
        conversation.setTitle(truncate(message, 30));
        conversation.setDeleted(0);
        conversationMapper.insert(conversation);
        return conversation;
    }

    private List<AiMessage> loadRecentHistory(Long convId) {
        // 先取较多候选（倒序），反转后按「完整轮次」裁剪；禁止按 LIMIT 20 简单截断
        List<AiMessage> desc = messageMapper.selectList(Wrappers.<AiMessage>lambdaQuery()
                .eq(AiMessage::getConversationId, convId)
                .ne(AiMessage::getRole, "system")
                .orderByDesc(AiMessage::getId)
                .last("LIMIT " + HISTORY_FETCH_LIMIT));
        List<AiMessage> ascending = desc == null ? new ArrayList<>() : new ArrayList<>(desc);
        Collections.reverse(ascending);
        return trimHistory(ascending);
    }

    /**
     * 按完整轮次裁剪历史消息：
     * <ul>
     *   <li>以 user 消息切分轮次，丢弃首个 user 之前的历史；</li>
     *   <li>校验 assistant tool_calls 与 tool 结果成对且顺序正确，不完整的轮次整体丢弃；</li>
     *   <li>从最近轮次向前保留，最多 {@value #MAX_HISTORY_TURNS} 轮且总消息数不超过 {@value #MAX_HISTORY_MESSAGES}。</li>
     * </ul>
     */
    List<AiMessage> trimHistory(List<AiMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return new ArrayList<>();
        }
        List<List<AiMessage>> turns = new ArrayList<>();
        List<AiMessage> current = null;
        for (AiMessage message : messages) {
            if (message == null) {
                continue;
            }
            if ("user".equals(message.getRole())) {
                current = new ArrayList<>();
                turns.add(current);
            }
            if (current != null) {
                current.add(message);
            }
        }

        List<List<AiMessage>> validTurns = new ArrayList<>();
        for (List<AiMessage> turn : turns) {
            if (isCompleteTurn(turn)) {
                validTurns.add(turn);
            }
        }

        List<List<AiMessage>> keptTurns = new ArrayList<>();
        int total = 0;
        for (int i = validTurns.size() - 1; i >= 0; i--) {
            if (keptTurns.size() >= MAX_HISTORY_TURNS) {
                break;
            }
            List<AiMessage> turn = validTurns.get(i);
            if (total + turn.size() > MAX_HISTORY_MESSAGES) {
                break;
            }
            keptTurns.add(turn);
            total += turn.size();
        }
        Collections.reverse(keptTurns);

        List<AiMessage> result = new ArrayList<>();
        for (List<AiMessage> turn : keptTurns) {
            result.addAll(turn);
        }
        return result;
    }

    /**
     * 校验一个轮次是否完整：以 user 开头，tool_calls 与 tool 结果成对且顺序正确，无孤立 tool 消息。
     */
    private boolean isCompleteTurn(List<AiMessage> turn) {
        if (turn == null || turn.isEmpty() || !"user".equals(turn.get(0).getRole())) {
            return false;
        }
        Set<String> pendingCallIds = new HashSet<>();
        for (AiMessage message : turn) {
            String role = message.getRole();
            if ("assistant".equals(role) && StringUtils.hasText(message.getToolCalls())) {
                try {
                    JsonNode node = objectMapper.readTree(message.getToolCalls());
                    if (!node.isArray()) {
                        return false;
                    }
                    for (JsonNode call : node) {
                        String id = call.path("id").asText(null);
                        if (!StringUtils.hasText(id)) {
                            return false;
                        }
                        pendingCallIds.add(id);
                    }
                } catch (Exception e) {
                    return false;
                }
            } else if ("tool".equals(role)) {
                String callId = message.getToolCallId();
                if (!StringUtils.hasText(callId) || !pendingCallIds.contains(callId)) {
                    return false;
                }
                pendingCallIds.remove(callId);
            }
        }
        return pendingCallIds.isEmpty();
    }

    private Long persistAssistantMessage(Long convId, String content, String toolCallsJson) {
        AiMessage message = new AiMessage();
        message.setConversationId(convId);
        message.setRole("assistant");
        message.setContent(content);
        message.setToolCalls(toolCallsJson);
        message.setDeleted(0);
        messageMapper.insert(message);
        return message.getId();
    }

    private Map<String, Object> systemMessage(String prompt) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "system");
        message.put("content", prompt);
        return message;
    }

    private Map<String, Object> simpleMessage(String role, String content) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", role);
        message.put("content", content == null ? "" : content);
        return message;
    }

    private Map<String, Object> toOpenAiMessage(AiMessage item) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", item.getRole());
        if ("assistant".equals(item.getRole())) {
            if (StringUtils.hasText(item.getContent())) {
                message.put("content", item.getContent());
            }
            if (StringUtils.hasText(item.getToolCalls())) {
                try {
                    JsonNode node = objectMapper.readTree(item.getToolCalls());
                    message.put("tool_calls", node);
                } catch (Exception e) {
                    log.warn("历史消息 tool_calls 解析失败, messageId={}", item.getId());
                }
            }
            if (!message.containsKey("content") && !message.containsKey("tool_calls")) {
                message.put("content", "");
            }
        } else if ("tool".equals(item.getRole())) {
            message.put("tool_call_id", item.getToolCallId());
            message.put("content", item.getContent() == null ? "" : item.getContent());
        } else {
            message.put("content", item.getContent() == null ? "" : item.getContent());
        }
        return message;
    }

    private Map<String, Object> parseArguments(String arguments) {
        if (!StringUtils.hasText(arguments)) {
            return new LinkedHashMap<>();
        }
        try {
            JsonNode node = objectMapper.readTree(arguments);
            if (node == null || !node.isObject()) {
                return null;
            }
            return objectMapper.convertValue(node, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            return null;
        }
    }

    private Map<String, Object> doneData(Long convId, Long messageId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("conversationId", convId);
        data.put("messageId", messageId);
        return data;
    }

    private Map<String, Object> errorData(String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("message", message);
        return data;
    }

    private String safeWrite(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }

    /**
     * 参数摘要：对手机号 / 身份证号脱敏后截断。
     */
    private String summarize(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        String sanitized = text
                .replaceAll("(?<!\\d)(\\d{6})\\d{8}(\\d{3}[0-9Xx])(?!\\d)", "$1********$2")
                .replaceAll("(?<!\\d)(1[3-9]\\d)\\d{4}(\\d{4})(?!\\d)", "$1****$2");
        return truncate(sanitized, maxLength);
    }

    private String truncate(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }
}
