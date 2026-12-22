package com.example.elderhealthexam.assistant.agent;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具注册表（白名单 + 角色过滤）。
 */
@Component
public class ToolRegistry {

    private final Map<String, Tool> tools;

    public ToolRegistry(List<Tool> toolList) {
        Map<String, Tool> map = new LinkedHashMap<>();
        if (toolList != null) {
            for (Tool tool : toolList) {
                map.put(tool.name(), tool);
            }
        }
        this.tools = Collections.unmodifiableMap(map);
    }

    /**
     * 按名称获取工具，不校验角色（仅供内部/测试使用，执行前请使用 {@link #get(String, String)}）。
     */
    public Tool get(String name) {
        return name == null ? null : tools.get(name);
    }

    /**
     * 按名称与当前角色获取工具；工具不存在或当前角色无权调用时返回 null。
     */
    public Tool get(String name, String role) {
        Tool tool = get(name);
        if (tool == null || role == null || !tool.allowedRoles().contains(role)) {
            return null;
        }
        return tool;
    }

    /**
     * 构建 OpenAI 协议的 tools 定义数组（全部工具）。
     */
    public List<Map<String, Object>> definitions() {
        return buildDefinitions(tools.values());
    }

    /**
     * 按角色构建 OpenAI 协议的 tools 定义数组，只包含当前角色可用的工具。
     */
    public List<Map<String, Object>> definitions(String role) {
        if (role == null) {
            return Collections.emptyList();
        }
        List<Tool> allowed = new ArrayList<>();
        for (Tool tool : tools.values()) {
            if (tool.allowedRoles().contains(role)) {
                allowed.add(tool);
            }
        }
        return buildDefinitions(allowed);
    }

    private List<Map<String, Object>> buildDefinitions(Iterable<Tool> source) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Tool tool : source) {
            Map<String, Object> function = new LinkedHashMap<>();
            function.put("name", tool.name());
            function.put("description", tool.description());
            function.put("parameters", tool.parametersSchema());

            Map<String, Object> def = new LinkedHashMap<>();
            def.put("type", "function");
            def.put("function", function);
            result.add(def);
        }
        return result;
    }
}
