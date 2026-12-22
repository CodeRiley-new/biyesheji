package com.example.elderhealthexam.assistant.agent;

import java.util.Map;
import java.util.Set;

/**
 * Agent 工具接口。
 * <p>所有工具必须声明 JSON Schema 参数与可调用角色，身份只能来自 {@link ToolContext}，
 * 不接受模型传入的 userId。</p>
 */
public interface Tool {

    /** 工具名称（白名单标识，与 OpenAI function name 一致） */
    String name();

    /** 允许调用该工具的角色集合（ELDER / COMMUNITY_ADMIN / SYS_ADMIN） */
    Set<String> allowedRoles();

    /** 工具描述（提供给模型） */
    String description();

    /** 开始执行时的中文友好文案 */
    String label();

    /** 执行结束时的中文友好文案 */
    default String endLabel() {
        return label();
    }

    /** JSON Schema 参数定义 */
    Map<String, Object> parametersSchema();

    /**
     * 执行工具。
     *
     * @param context 调用上下文（当前用户、会话、traceId、事件通道）
     * @param args    模型传入的参数（已解析为 Map）
     * @return 精简后的业务结果
     */
    Object execute(ToolContext context, Map<String, Object> args);
}
