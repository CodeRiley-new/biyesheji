package com.example.elderhealthexam.assistant.agent;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 系统提示词构建器。
 * <p>按角色加载不同提示词：ELDER 使用预约助手提示词，COMMUNITY_ADMIN / SYS_ADMIN
 * 使用派单助手提示词；再追加当前时间（Asia/Shanghai）与当前用户角色 / 显示名
 * （不包含手机号、身份证号）。</p>
 */
@Slf4j
@Component
public class PromptBuilder {

    private static final String ELDER_PROMPT_LOCATION = "assistant/system-prompt-elder.txt";
    private static final String ADMIN_PROMPT_LOCATION = "assistant/system-prompt-admin.txt";
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final String DEFAULT_PROMPT = "你是社区上门体检预约助手，只处理当前登录用户的预约相关事务。"
            + "只能通过工具获取业务数据，绝不编造信息。";

    public String build(String role, String name) {
        String base = loadPrompt(role);
        String now = LocalDateTime.now(ZONE).format(TIME_FORMAT);
        return base
                + "\n\n当前时间：" + now
                + "\n当前用户角色：" + (role == null ? "" : role)
                + "\n当前用户姓名：" + (name == null ? "" : name);
    }

    private String loadPrompt(String role) {
        boolean admin = "COMMUNITY_ADMIN".equals(role) || "SYS_ADMIN".equals(role);
        String location = admin ? ADMIN_PROMPT_LOCATION : ELDER_PROMPT_LOCATION;
        ClassPathResource resource = new ClassPathResource(location);
        try (InputStream in = resource.getInputStream()) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
            return text.isEmpty() ? DEFAULT_PROMPT : text;
        } catch (IOException e) {
            log.warn("加载系统提示词失败，使用默认提示词: {}", e.getClass().getSimpleName());
            return DEFAULT_PROMPT;
        }
    }
}
