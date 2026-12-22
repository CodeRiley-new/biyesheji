package com.example.elderhealthexam.assistant.agent;

import com.example.elderhealthexam.assistant.entity.AiMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 历史消息按完整轮次裁剪测试。
 */
class HistoryTrimTest {

    private final AgentRuntime runtime = new AgentRuntime(
            null, null, null, null, null, null, null, new ObjectMapper());

    @Test
    @DisplayName("100 条含 tool_calls/tool 的历史裁剪后保持成对、无孤立 tool、保留最近完整轮次")
    void shouldTrimHistoryByCompleteTurns() {
        List<AiMessage> history = new ArrayList<>();
        long id = 1;
        // 构造 20 个完整轮次，每个轮次 5 条：user -> assistant(tool_calls) -> tool -> assistant(tool_calls) -> ... 简化为 4 条
        for (int turn = 1; turn <= 20; turn++) {
            String callId = "call_" + turn;
            history.add(message(id++, "user", "用户消息" + turn, null, null));
            history.add(message(id++, "assistant", null,
                    "[{\"id\":\"" + callId + "\",\"type\":\"function\",\"function\":{\"name\":\"listMyElderly\",\"arguments\":\"{}\"}}]",
                    null));
            history.add(message(id++, "tool", "{\"success\":true}", null, callId));
            history.add(message(id++, "assistant", "回答" + turn, null, null));
            // 再加一个无工具的普通轮次，使总数接近 100
            history.add(message(id++, "user", "普通用户消息" + turn, null, null));
            history.add(message(id++, "assistant", "普通回答" + turn, null, null));
        }
        // 共 120 条，再加一条孤立的 tool 消息在开头，裁剪后必须被丢弃
        List<AiMessage> withOrphan = new ArrayList<>();
        withOrphan.add(message(id++, "tool", "孤立结果", null, "orphan_call"));
        withOrphan.addAll(history);
        assertEquals(121, withOrphan.size());

        List<AiMessage> trimmed = runtime.trimHistory(withOrphan);

        assertFalse(trimmed.isEmpty());
        assertTrue(trimmed.size() <= 60, "历史消息总数不能超过硬上限 60");
        assertEquals("user", trimmed.get(0).getRole(), "第一条不能是孤立的 tool 消息");

        // 校验 tool_calls 与 tool 成对、顺序正确
        List<String> pending = new ArrayList<>();
        for (AiMessage msg : trimmed) {
            if ("assistant".equals(msg.getRole()) && msg.getToolCalls() != null) {
                assertTrue(msg.getToolCalls().contains("call_"));
                // 从 JSON 中提取 call_id
                String callId = extractCallId(msg.getToolCalls());
                pending.add(callId);
            } else if ("tool".equals(msg.getRole())) {
                assertTrue(pending.remove(msg.getToolCallId()), "tool 消息必须成对出现且顺序正确");
            }
        }
        assertTrue(pending.isEmpty(), "不能有缺失 tool 结果的 tool_calls");

        // 应保留最近的完整轮次
        boolean hasLatest = trimmed.stream().anyMatch(m -> "回答20".equals(m.getContent())
                || "普通回答20".equals(m.getContent()));
        assertTrue(hasLatest, "应保留最近轮次");
        boolean hasOldest = trimmed.stream().anyMatch(m -> "回答1".equals(m.getContent()));
        assertFalse(hasOldest, "过老的轮次应被裁掉");
    }

    @Test
    @DisplayName("缺失 tool 结果的轮次整体丢弃，不产生孤立 tool_calls")
    void shouldDropIncompleteTurn() {
        List<AiMessage> history = new ArrayList<>();
        // 不完整轮次：assistant tool_calls 后面没有 tool 结果
        history.add(message(1, "user", "你好", null, null));
        history.add(message(2, "assistant", null,
                "[{\"id\":\"call_x\",\"type\":\"function\",\"function\":{\"name\":\"listMyElderly\",\"arguments\":\"{}\"}}]",
                null));
        List<AiMessage> trimmed = runtime.trimHistory(history);
        assertTrue(trimmed.isEmpty());
    }

    private AiMessage message(long id, String role, String content, String toolCalls, String toolCallId) {
        AiMessage message = new AiMessage();
        message.setId(id);
        message.setRole(role);
        message.setContent(content);
        message.setToolCalls(toolCalls);
        message.setToolCallId(toolCallId);
        return message;
    }

    private String extractCallId(String toolCallsJson) {
        int start = toolCallsJson.indexOf("\"id\":\"");
        int from = start + "\"id\":\"".length();
        int end = toolCallsJson.indexOf('"', from);
        return toolCallsJson.substring(from, end);
    }
}
