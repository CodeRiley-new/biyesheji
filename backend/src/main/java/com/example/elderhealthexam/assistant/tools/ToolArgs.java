package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 工具参数读取与基础类型校验的辅助方法。
 */
final class ToolArgs {

    private ToolArgs() {
    }

    static Long getLong(Map<String, Object> args, String key) {
        Object value = args == null ? null : args.get(key);
        if (value == null || (value instanceof String s && !StringUtils.hasText(s))) {
            return null;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.parseLong(value.toString().trim());
        } catch (NumberFormatException e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "参数 " + key + " 必须为数字");
        }
    }

    static Integer getInt(Map<String, Object> args, String key) {
        Long value = getLong(args, key);
        if (value == null) {
            return null;
        }
        return value.intValue();
    }

    static String getString(Map<String, Object> args, String key) {
        Object value = args == null ? null : args.get(key);
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 读取字符串数组参数；支持数组或逗号分隔字符串。
     */
    static List<String> getStringList(Map<String, Object> args, String key) {
        Object value = args == null ? null : args.get(key);
        if (value == null) {
            return null;
        }
        List<String> result = new ArrayList<>();
        if (value instanceof Collection<?> collection) {
            for (Object item : collection) {
                if (item != null && StringUtils.hasText(item.toString())) {
                    result.add(item.toString().trim());
                }
            }
        } else {
            String text = value.toString();
            if (StringUtils.hasText(text)) {
                for (String part : text.split(",")) {
                    if (StringUtils.hasText(part)) {
                        result.add(part.trim());
                    }
                }
            }
        }
        return result;
    }

    /**
     * 校验当前工具调用角色；不满足时抛出无权限业务异常。
     */
    static void requireRole(ToolContext context, String... roles) {
        String role = context == null ? null : context.getRole();
        for (String allowed : roles) {
            if (allowed.equals(role)) {
                return;
            }
        }
        throw new BusinessException(ResultCode.FORBIDDEN, "当前账号无权执行该操作");
    }
}
