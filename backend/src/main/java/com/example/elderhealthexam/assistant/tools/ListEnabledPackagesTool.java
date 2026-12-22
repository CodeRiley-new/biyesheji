package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.service.ExamPackageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 工具：查询启用中的体检套餐（最多 10 条）。
 */
@Component
@RequiredArgsConstructor
public class ListEnabledPackagesTool implements Tool {

    private static final int MAX_RESULT = 10;

    private final ExamPackageService examPackageService;

    @Override
    public String name() {
        return "listEnabledPackages";
    }

    @Override
    public String description() {
        return "查询当前启用中的体检套餐列表，可按关键字过滤，最多返回 10 条。返回套餐编号、名称、价格、耗时、适用人群与说明。";
    }

    @Override
    public String label() {
        return "正在查询体检套餐";
    }

    @Override
    public String endLabel() {
        return "已查询体检套餐";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("ELDER");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        Map<String, Object> keyword = new LinkedHashMap<>();
        keyword.put("type", "string");
        keyword.put("description", "可选，按套餐名称、说明或适用人群模糊过滤");
        properties.put("keyword", keyword);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of());
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        String keyword = ToolArgs.getString(args, "keyword");
        List<ExamPackage> packages = examPackageService.listEnabled();
        List<Map<String, Object>> result = new ArrayList<>();
        if (packages == null) {
            return result;
        }
        String kw = StringUtils.hasText(keyword) ? keyword.toLowerCase(Locale.ROOT) : null;
        for (ExamPackage pkg : packages) {
            if (kw != null) {
                String text = (safe(pkg.getPackageName()) + safe(pkg.getDescription()) + safe(pkg.getTargetCrowd()))
                        .toLowerCase(Locale.ROOT);
                if (!text.contains(kw)) {
                    continue;
                }
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", pkg.getId());
            item.put("packageName", pkg.getPackageName());
            item.put("price", pkg.getPrice());
            item.put("duration", pkg.getDuration());
            item.put("targetCrowd", pkg.getTargetCrowd());
            item.put("description", pkg.getDescription());
            result.add(item);
            if (result.size() >= MAX_RESULT) {
                break;
            }
        }
        return result;
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
