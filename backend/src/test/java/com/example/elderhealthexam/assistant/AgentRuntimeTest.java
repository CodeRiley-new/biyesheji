package com.example.elderhealthexam.assistant;

import com.example.elderhealthexam.assistant.agent.AgentRuntime;
import com.example.elderhealthexam.assistant.agent.ChatResult;
import com.example.elderhealthexam.assistant.agent.LlmClient;
import com.example.elderhealthexam.assistant.agent.LlmResponse;
import com.example.elderhealthexam.assistant.agent.PromptBuilder;
import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.assistant.agent.ToolRegistry;
import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.example.elderhealthexam.assistant.entity.AiConversation;
import com.example.elderhealthexam.assistant.entity.AiMessage;
import com.example.elderhealthexam.assistant.entity.AiToolCall;
import com.example.elderhealthexam.assistant.mapper.AiConversationMapper;
import com.example.elderhealthexam.assistant.mapper.AiMessageMapper;
import com.example.elderhealthexam.assistant.mapper.AiToolCallMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.AbstractMap;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AgentRuntime 单元测试：使用 fake LlmClient，不访问真实大模型。
 */
class AgentRuntimeTest {

    private AiConversationMapper conversationMapper;
    private AiMessageMapper messageMapper;
    private AiToolCallMapper toolCallMapper;
    private ObjectMapper objectMapper;
    private AssistantProperties properties;
    private FakeLlmClient llmClient;
    private List<AiMessage> insertedMessages;
    private List<AiToolCall> insertedToolCalls;
    private AtomicLong messageIdSeq;

    @BeforeEach
    void setUp() {
        conversationMapper = mock(AiConversationMapper.class);
        messageMapper = mock(AiMessageMapper.class);
        toolCallMapper = mock(AiToolCallMapper.class);
        objectMapper = new ObjectMapper();
        properties = new AssistantProperties();
        llmClient = new FakeLlmClient();
        insertedMessages = new ArrayList<>();
        insertedToolCalls = new ArrayList<>();
        messageIdSeq = new AtomicLong(100);

        when(conversationMapper.insert(any(AiConversation.class))).thenAnswer(invocation -> {
            AiConversation conversation = invocation.getArgument(0);
            conversation.setId(1L);
            return 1;
        });
        when(messageMapper.insert(any(AiMessage.class))).thenAnswer(invocation -> {
            AiMessage message = invocation.getArgument(0);
            message.setId(messageIdSeq.getAndIncrement());
            insertedMessages.add(message);
            return 1;
        });
        when(messageMapper.selectList(any())).thenReturn(new ArrayList<>());
        when(toolCallMapper.insert(any(AiToolCall.class))).thenAnswer(invocation -> {
            insertedToolCalls.add(invocation.getArgument(0));
            return 1;
        });
    }

    private AgentRuntime newRuntime(Tool tool) {
        ToolRegistry registry = new ToolRegistry(tool == null ? List.of() : List.of(tool));
        return new AgentRuntime(llmClient, registry, new PromptBuilder(), properties,
                conversationMapper, messageMapper, toolCallMapper, objectMapper);
    }

    @Test
    @DisplayName("先返回 tool_calls 再返回最终文本：工具执行、消息顺序与 SSE 事件均正确")
    void shouldExecuteToolThenReturnFinalAnswer() {
        AtomicInteger executions = new AtomicInteger();
        Tool tool = new TestTool("listMyElderly", () -> {
            executions.incrementAndGet();
            return List.of(Map.of("id", 1, "name", "张大爷"));
        });
        llmClient.enqueue(LlmResponse.builder()
                .toolCalls(List.of(new LlmResponse.ToolCall("call_1", "listMyElderly", "{}")))
                .build());
        llmClient.enqueue(LlmResponse.builder().content("已经帮您查到老人档案了。").build());

        List<Map.Entry<String, Object>> events = new ArrayList<>();
        AgentRuntime runtime = newRuntime(tool);

        ChatResult result = runtime.chat(4L, "elder", "ELDER", null, "帮我查档案",
                (event, data) -> events.add(new AbstractMap.SimpleEntry<>(event, data)));

        assertEquals(1L, result.conversationId());
        assertNotNull(result.messageId());
        assertEquals(1, executions.get());
        assertEquals(2, llmClient.capturedMessages.size());

        // 第一次调用：system + 本轮 user
        List<Map<String, Object>> firstCall = llmClient.capturedMessages.get(0);
        assertEquals(2, firstCall.size());
        assertEquals("system", firstCall.get(0).get("role"));
        assertEquals("user", firstCall.get(1).get("role"));
        assertTrue(String.valueOf(firstCall.get(0).get("content")).contains("当前时间："));

        // 第二次调用：system + user + assistant(tool_calls) + tool
        List<Map<String, Object>> secondCall = llmClient.capturedMessages.get(1);
        assertEquals(4, secondCall.size());
        assertEquals("system", secondCall.get(0).get("role"));
        assertEquals("user", secondCall.get(1).get("role"));
        assertEquals("assistant", secondCall.get(2).get("role"));
        assertNotNull(secondCall.get(2).get("tool_calls"));
        assertEquals("tool", secondCall.get(3).get("role"));
        assertEquals("call_1", secondCall.get(3).get("tool_call_id"));
        assertTrue(String.valueOf(secondCall.get(3).get("content")).contains("\"success\":true"));

        // 落库顺序：user -> assistant(tool_calls) -> tool -> assistant(最终答案)
        assertEquals(4, insertedMessages.size());
        assertEquals("user", insertedMessages.get(0).getRole());
        assertEquals("assistant", insertedMessages.get(1).getRole());
        assertNotNull(insertedMessages.get(1).getToolCalls());
        assertTrue(insertedMessages.get(1).getToolCalls().contains("listMyElderly"));
        assertEquals("tool", insertedMessages.get(2).getRole());
        assertEquals("call_1", insertedMessages.get(2).getToolCallId());
        assertEquals("assistant", insertedMessages.get(3).getRole());
        assertEquals("已经帮您查到老人档案了。", insertedMessages.get(3).getContent());

        // 审计记录
        assertEquals(1, insertedToolCalls.size());
        assertEquals(1, insertedToolCalls.get(0).getSuccess());
        assertEquals("listMyElderly", insertedToolCalls.get(0).getToolName());

        // SSE 事件顺序：tool start -> tool end -> delta -> done
        List<String> eventNames = events.stream().map(Map.Entry::getKey).toList();
        assertEquals(List.of("tool", "tool", "delta", "done"), eventNames);
        assertEquals("start", ((Map<?, ?>) events.get(0).getValue()).get("status"));
        assertEquals("end", ((Map<?, ?>) events.get(1).getValue()).get("status"));
        assertEquals("已经帮您查到老人档案了。", ((Map<?, ?>) events.get(2).getValue()).get("content"));
        assertEquals(1L, ((Map<?, ?>) events.get(3).getValue()).get("conversationId"));
    }

    @Test
    @DisplayName("超过 max-steps 时返回兜底文案")
    void shouldReturnFallbackWhenMaxStepsExceeded() {
        properties.setMaxSteps(2);
        Tool tool = new TestTool("listMyElderly", () -> List.of());
        LlmResponse toolCallResponse = LlmResponse.builder()
                .toolCalls(List.of(new LlmResponse.ToolCall("call_1", "listMyElderly", "{}")))
                .build();
        llmClient.enqueue(toolCallResponse);
        llmClient.enqueue(toolCallResponse);

        List<Map.Entry<String, Object>> events = new ArrayList<>();
        AgentRuntime runtime = newRuntime(tool);

        ChatResult result = runtime.chat(4L, "elder", "ELDER", null, "帮我查档案",
                (event, data) -> events.add(new AbstractMap.SimpleEntry<>(event, data)));

        assertEquals(2, llmClient.capturedMessages.size());
        assertNotNull(result.messageId());
        AiMessage lastMessage = insertedMessages.get(insertedMessages.size() - 1);
        assertEquals("assistant", lastMessage.getRole());
        assertEquals(AgentRuntime.FALLBACK_ANSWER, lastMessage.getContent());

        boolean hasFallbackDelta = events.stream()
                .filter(e -> "delta".equals(e.getKey()))
                .anyMatch(e -> AgentRuntime.FALLBACK_ANSWER.equals(((Map<?, ?>) e.getValue()).get("content")));
        assertTrue(hasFallbackDelta);
        assertEquals("done", events.get(events.size() - 1).getKey());
    }

    @Test
    @DisplayName("当前角色不可用的工具即使被模型硬编码调用也会被拒绝")
    void shouldRejectToolNotAllowedForRole() {
        AtomicInteger executions = new AtomicInteger();
        Tool adminTool = new TestTool("prepareDispatchAppointment", Set.of("COMMUNITY_ADMIN", "SYS_ADMIN"), () -> {
            executions.incrementAndGet();
            return Map.of("ok", true);
        });
        llmClient.enqueue(LlmResponse.builder()
                .toolCalls(List.of(new LlmResponse.ToolCall("call_admin", "prepareDispatchAppointment", "{}")))
                .build());
        llmClient.enqueue(LlmResponse.builder().content("这个工具我不能使用。").build());

        List<Map.Entry<String, Object>> events = new ArrayList<>();
        AgentRuntime runtime = newRuntime(adminTool);
        runtime.chat(4L, "elder", "ELDER", null, "帮我派单",
                (event, data) -> events.add(new AbstractMap.SimpleEntry<>(event, data)));

        assertEquals(0, executions.get());
        List<Map<String, Object>> secondCall = llmClient.capturedMessages.get(1);
        Map<String, Object> toolMessage = secondCall.get(secondCall.size() - 1);
        String toolContent = String.valueOf(toolMessage.get("content"));
        assertTrue(toolContent.contains("\"success\":false"));
        assertTrue(toolContent.contains("无权调用"));
        assertEquals(0, insertedToolCalls.get(0).getSuccess());
    }

    @Test
    @DisplayName("工具抛异常时转换为结构化错误回填给模型，不导致整个请求崩溃")
    void shouldConvertToolExceptionToStructuredError() {
        Tool failingTool = new TestTool("listMyElderly", () -> {
            throw new IllegalStateException("boom-stack-detail");
        });
        llmClient.enqueue(LlmResponse.builder()
                .toolCalls(List.of(new LlmResponse.ToolCall("call_1", "listMyElderly", "{}")))
                .build());
        llmClient.enqueue(LlmResponse.builder().content("抱歉，查询失败了，请稍后再试。").build());

        List<Map.Entry<String, Object>> events = new ArrayList<>();
        AgentRuntime runtime = newRuntime(failingTool);

        ChatResult result = runtime.chat(4L, "elder", "ELDER", null, "帮我查档案",
                (event, data) -> events.add(new AbstractMap.SimpleEntry<>(event, data)));

        assertNotNull(result.messageId());
        // 第二次 LLM 调用收到了失败的 tool 结果
        List<Map<String, Object>> secondCall = llmClient.capturedMessages.get(1);
        Map<String, Object> toolMessage = secondCall.get(secondCall.size() - 1);
        assertEquals("tool", toolMessage.get("role"));
        String toolContent = String.valueOf(toolMessage.get("content"));
        assertTrue(toolContent.contains("\"success\":false"));
        assertTrue(toolContent.contains("工具执行失败"));
        assertFalse(toolContent.contains("boom-stack-detail"));

        // 审计记录标记为失败
        assertEquals(1, insertedToolCalls.size());
        assertEquals(0, insertedToolCalls.get(0).getSuccess());
        // 工具 end 事件 success=false
        Map<?, ?> toolEnd = (Map<?, ?>) events.stream()
                .filter(e -> "tool".equals(e.getKey()))
                .map(Map.Entry::getValue)
                .filter(v -> "end".equals(((Map<?, ?>) v).get("status")))
                .findFirst().orElseThrow();
        assertEquals(false, toolEnd.get("success"));
        // 最终答案仍正常输出
        assertEquals("抱歉，查询失败了，请稍后再试。", ((Map<?, ?>) events.get(events.size() - 2).getValue()).get("content"));
    }

    /**
     * 假的 LLM 客户端：按队列返回预设响应并记录每次收到的消息。
     */
    private static class FakeLlmClient implements LlmClient {
        private final Deque<LlmResponse> responses = new ArrayDeque<>();
        private final List<List<Map<String, Object>>> capturedMessages = new ArrayList<>();

        void enqueue(LlmResponse response) {
            responses.addLast(response);
        }

        @Override
        public boolean isConfigured() {
            return true;
        }

        @Override
        public LlmResponse chat(List<Map<String, Object>> messages, List<Map<String, Object>> tools) {
            capturedMessages.add(new ArrayList<>(messages));
            LlmResponse response = responses.pollFirst();
            if (response == null) {
                return LlmResponse.builder().content("no more fake response").build();
            }
            return response;
        }
    }

    /**
     * 测试用工具。
     */
    private static class TestTool implements Tool {
        private final String name;
        private final Set<String> roles;
        private final java.util.function.Supplier<Object> supplier;

        TestTool(String name, java.util.function.Supplier<Object> supplier) {
            this(name, Set.of("ELDER"), supplier);
        }

        TestTool(String name, Set<String> roles, java.util.function.Supplier<Object> supplier) {
            this.name = name;
            this.roles = roles;
            this.supplier = supplier;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public Set<String> allowedRoles() {
            return roles;
        }

        @Override
        public String description() {
            return "测试工具";
        }

        @Override
        public String label() {
            return "正在执行测试工具";
        }

        @Override
        public Map<String, Object> parametersSchema() {
            return Map.of("type", "object", "properties", Map.of(), "required", List.of());
        }

        @Override
        public Object execute(ToolContext context, Map<String, Object> args) {
            return supplier.get();
        }
    }
}
