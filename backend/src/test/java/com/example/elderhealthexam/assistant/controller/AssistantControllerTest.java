package com.example.elderhealthexam.assistant.controller;

import com.example.elderhealthexam.assistant.agent.AgentEventSink;
import com.example.elderhealthexam.assistant.agent.AgentRuntime;
import com.example.elderhealthexam.assistant.agent.LlmClient;
import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.example.elderhealthexam.assistant.confirm.ConfirmationService;
import com.example.elderhealthexam.assistant.dto.AssistantChatRequest;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.service.UserService;
import com.example.elderhealthexam.utils.RedisUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AssistantController 传参测试：验证系统提示词使用真实姓名而不是登录名。
 */
class AssistantControllerTest {

    private AgentRuntime agentRuntime;
    private UserService userService;
    private AssistantController controller;

    @BeforeEach
    void setUp() {
        agentRuntime = mock(AgentRuntime.class);
        ConfirmationService confirmationService = mock(ConfirmationService.class);
        AssistantProperties properties = new AssistantProperties();
        properties.setRateLimitPerMinute(0);
        RedisUtils redisUtils = mock(RedisUtils.class);
        LlmClient llmClient = mock(LlmClient.class);
        when(llmClient.isConfigured()).thenReturn(true);
        userService = mock(UserService.class);

        Executor synchronousExecutor = Runnable::run;
        controller = new AssistantController(agentRuntime, confirmationService, properties,
                redisUtils, llmClient, new ObjectMapper(), userService, synchronousExecutor);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("聊天时传给 AgentRuntime 的姓名是真实姓名而不是登录名")
    void shouldPassRealNameInsteadOfUsername() {
        // 模拟登录名是手机号的账号，防止登录名被发送给外部模型
        SysUser principal = new SysUser();
        principal.setId(4L);
        principal.setUsername("13800000004");
        principal.setRole("ELDER");
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_ELDER")));
        SecurityContextHolder.getContext().setAuthentication(authentication);

        SysUser dbUser = new SysUser();
        dbUser.setId(4L);
        dbUser.setUsername("13800000004");
        dbUser.setRealName("张大爷");
        dbUser.setRole("ELDER");
        when(userService.getByUserId(4L)).thenReturn(dbUser);
        when(agentRuntime.chat(eq(4L), eq("张大爷"), eq("ELDER"), isNull(), eq("你好"), any(AgentEventSink.class)))
                .thenReturn(new com.example.elderhealthexam.assistant.agent.ChatResult(1L, 2L));

        AssistantChatRequest request = new AssistantChatRequest();
        request.setConversationId(null);
        request.setMessage("你好");

        assertNotNull(controller.chatStream(request));
        verify(agentRuntime).chat(eq(4L), eq("张大爷"), eq("ELDER"), isNull(),
                eq("你好"), any(AgentEventSink.class));
    }
}
