package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.assistant.faq.FaqSearchService;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工具：检索 FAQ 知识库（所有助手角色可用）。
 */
@Component
@RequiredArgsConstructor
public class SearchFaqTool implements Tool {

    private final FaqSearchService faqSearchService;

    @Override
    public String name() {
        return "searchFaq";
    }

    @Override
    public String description() {
        return "检索社区上门体检常见问题（FAQ）。适用于流程、政策、注意事项类问题；"
                + "返回命中的问题、答案和相似度。未配置知识库或未命中时会返回明确状态。";
    }

    @Override
    public String label() {
        return "正在检索常见问题";
    }

    @Override
    public String endLabel() {
        return "已检索常见问题";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("ELDER", "COMMUNITY_ADMIN", "SYS_ADMIN");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> question = new LinkedHashMap<>();
        question.put("type", "string");
        question.put("description", "要检索的问题");

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("question", question);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("question"));
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        ToolArgs.requireRole(context, "ELDER", "COMMUNITY_ADMIN", "SYS_ADMIN");
        String question = ToolArgs.getString(args, "question");
        if (!StringUtils.hasText(question)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请输入要查询的问题");
        }
        return faqSearchService.search(question);
    }
}
