package com.example.elderhealthexam.assistant.controller;

import com.example.elderhealthexam.assistant.agent.AgentEventSink;
import com.example.elderhealthexam.assistant.agent.AgentRuntime;
import com.example.elderhealthexam.assistant.agent.LlmClient;
import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.example.elderhealthexam.assistant.confirm.ConfirmationService;
import com.example.elderhealthexam.assistant.dto.AssistantChatRequest;
import com.example.elderhealthexam.assistant.dto.AssistantConfirmRequest;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.service.UserService;
import com.example.elderhealthexam.utils.RedisUtils;
import com.example.elderhealthexam.utils.SecurityUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * AI 助手接口：ELDER 使用预约助手，COMMUNITY_ADMIN / SYS_ADMIN 使用派单助手；DOCTOR 不开放。
 */
@Slf4j
@RestController
@RequestMapping("/api/assistant")
@Tag(name = "AI 预约助手", description = "老人/家属的预约事务助手（查询套餐、时段、预约并两阶段确认下单）")
@SecurityRequirement(name = "Bearer")
public class AssistantController {

    private static final long SSE_TIMEOUT_MS = 180_000L;

    private final AgentRuntime agentRuntime;
    private final ConfirmationService confirmationService;
    private final AssistantProperties properties;
    private final RedisUtils redisUtils;
    private final LlmClient llmClient;
    private final ObjectMapper objectMapper;
    private final UserService userService;
    private final Executor assistantExecutor;

    public AssistantController(AgentRuntime agentRuntime,
                               ConfirmationService confirmationService,
                               AssistantProperties properties,
                               RedisUtils redisUtils,
                               LlmClient llmClient,
                               ObjectMapper objectMapper,
                               UserService userService,
                               @Qualifier("assistantExecutor") Executor assistantExecutor) {
        this.agentRuntime = agentRuntime;
        this.confirmationService = confirmationService;
        this.properties = properties;
        this.redisUtils = redisUtils;
        this.llmClient = llmClient;
        this.objectMapper = objectMapper;
        this.userService = userService;
        this.assistantExecutor = assistantExecutor;
    }

    /**
     * 流式对话接口（SSE）。LLM 调用本身为非流式，最终文本以 delta 事件一次性送达。
     */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAnyRole('ELDER', 'COMMUNITY_ADMIN', 'SYS_ADMIN')")
    @Operation(summary = "AI 助手流式对话",
            description = "ELDER 为预约助手，COMMUNITY_ADMIN / SYS_ADMIN 为派单助手；返回 text/event-stream")
    public SseEmitter chatStream(@RequestBody(required = false) AssistantChatRequest request) {
        SysUser user = SecurityUtils.requireCurrentUser();
        SecurityContext securityContext = SecurityContextHolder.getContext();
        String displayName = resolveDisplayName(user);

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        try {
            assistantExecutor.execute(() -> {
                // 异步线程内显式恢复提交任务前捕获的 SecurityContext，避免依赖 ThreadLocal 默认值
                SecurityContextHolder.setContext(securityContext);
                try {
                    handleChat(user.getId(), displayName, user.getRole(), request, emitter);
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
        } catch (Exception e) {
            log.warn("提交 AI 助手任务失败: {}", e.getClass().getSimpleName());
            sendErrorQuietly(emitter, "助手当前较忙，请稍后再试");
            emitter.complete();
        }
        return emitter;
    }

    private void handleChat(Long userId, String displayName, String role,
                            AssistantChatRequest request, SseEmitter emitter) {
        try {
            if (!properties.isEnabled()) {
                sendErrorEvent(emitter, "AI 服务尚未开启，请联系管理员");
                return;
            }
            if (request == null || !StringUtils.hasText(request.getMessage())) {
                sendErrorEvent(emitter, "请输入您的问题");
                return;
            }
            String message = request.getMessage().trim();
            int maxChars = properties.getMaxInputChars();
            if (maxChars > 0 && message.length() > maxChars) {
                sendErrorEvent(emitter, "消息内容过长，请控制在 " + maxChars + " 字以内");
                return;
            }
            if (llmClient == null || !llmClient.isConfigured()) {
                sendErrorEvent(emitter, "AI 服务尚未配置，请联系管理员");
                return;
            }
            if (isRateLimited(userId)) {
                sendErrorEvent(emitter, "消息太频繁，请稍后再试");
                return;
            }

            AgentEventSink sink = (event, data) -> sendEvent(emitter, event, data);
            agentRuntime.chat(userId, displayName, role, request.getConversationId(), message, sink);
        } catch (SseDisconnectedException e) {
            log.debug("AI 助手 SSE 连接已断开, userId={}", userId);
        } catch (BusinessException e) {
            sendErrorQuietly(emitter, e.getMessage(), e.getCode());
        } catch (Exception e) {
            log.error("AI 助手处理异常, userId={}", userId, e);
            sendErrorQuietly(emitter, "系统繁忙，请稍后重试", null);
        } finally {
            try {
                emitter.complete();
            } catch (Exception ignored) {
                // 连接可能已断开，忽略完成异常
            }
        }
    }

    /**
     * 两阶段确认：只有用户点击确认卡片后才真正执行预约 / 取消 / 修改 / 派单。
     */
    @PostMapping("/confirm")
    @PreAuthorize("hasAnyRole('ELDER', 'COMMUNITY_ADMIN', 'SYS_ADMIN')")
    @Operation(summary = "确认待确认动作", description = "消耗待确认令牌并执行对应业务动作")
    public Result<Map<String, Object>> confirm(@RequestBody(required = false) AssistantConfirmRequest request) {
        if (request == null || !StringUtils.hasText(request.getConfirmationId())) {
            return Result.error(ResultCode.PARAM_ERROR, "确认标识不能为空");
        }
        Long userId = SecurityUtils.getCurrentUserId();
        Map<String, Object> data = confirmationService.confirm(request.getConfirmationId().trim());
        // 仅记录动作、单号与预约 ID，不记录手机号等敏感信息
        log.info("AI确认执行成功, userId={}, action={}, appointmentId={}, appointmentNo={}",
                userId, data.get("action"), data.get("appointmentId"), data.get("appointmentNo"));
        String message = data.get("message") == null ? "操作成功" : String.valueOf(data.get("message"));
        return Result.success(message, data);
    }

    /**
     * 解析当前用户显示名：优先真实姓名，取不到回退用户名。
     */
    private String resolveDisplayName(SysUser principal) {
        try {
            if (principal.getId() != null) {
                SysUser dbUser = userService.getByUserId(principal.getId());
                if (dbUser != null && StringUtils.hasText(dbUser.getRealName())) {
                    return dbUser.getRealName();
                }
            }
        } catch (Exception e) {
            log.debug("查询用户真实姓名失败，回退用户名: {}", e.getClass().getSimpleName());
        }
        if (StringUtils.hasText(principal.getRealName())) {
            return principal.getRealName();
        }
        return principal.getUsername();
    }

    /**
     * 按用户每分钟限流，Redis 不可用时降级放行。
     */
    private boolean isRateLimited(Long userId) {
        int limit = properties.getRateLimitPerMinute();
        if (limit <= 0) {
            return false;
        }
        long minute = System.currentTimeMillis() / 60_000L;
        String key = "assistant:rate:" + userId + ":" + minute;
        long count = redisUtils.increment(key);
        if (count <= 0L) {
            // Redis 不可用时 increment 返回 0，降级放行
            return false;
        }
        if (count == 1L) {
            redisUtils.expire(key, 60, TimeUnit.SECONDS);
        }
        return count > limit;
    }

    private void sendEvent(SseEmitter emitter, String event, Object data) {
        try {
            String json = objectMapper.writeValueAsString(data);
            emitter.send(SseEmitter.event().name(event).data(json));
        } catch (IOException e) {
            throw new SseDisconnectedException();
        } catch (Exception e) {
            throw new SseDisconnectedException();
        }
    }

    private void sendErrorEvent(SseEmitter emitter, String message) {
        sendErrorEvent(emitter, message, null);
    }

    private void sendErrorEvent(SseEmitter emitter, String message, Integer code) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("message", message);
        if (code != null) {
            data.put("code", code);
        }
        sendEvent(emitter, "error", data);
    }

    private void sendErrorQuietly(SseEmitter emitter, String message) {
        sendErrorQuietly(emitter, message, null);
    }

    private void sendErrorQuietly(SseEmitter emitter, String message, Integer code) {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("message", message);
            if (code != null) {
                data.put("code", code);
            }
            emitter.send(SseEmitter.event().name("error").data(objectMapper.writeValueAsString(data)));
        } catch (Exception ignored) {
            // 连接已断开或序列化失败，忽略
        }
    }

    /**
     * SSE 连接已断开，用于中断后续处理。
     */
    private static class SseDisconnectedException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
