package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.entity.Elderly;
import com.example.elderhealthexam.service.ElderlyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工具：查询当前登录用户名下的老人档案。
 * <p>不返回身份证号。</p>
 */
@Component
@RequiredArgsConstructor
public class ListMyElderlyTool implements Tool {

    private final ElderlyService elderlyService;

    @Override
    public String name() {
        return "listMyElderly";
    }

    @Override
    public String description() {
        return "查询当前登录用户名下的老人档案列表，返回老人编号、姓名、性别、年龄、电话、地址、病史、过敏史、行动能力。";
    }

    @Override
    public String label() {
        return "正在查询您的老人档案";
    }

    @Override
    public String endLabel() {
        return "已查询您的老人档案";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("ELDER");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", new LinkedHashMap<>());
        schema.put("required", List.of());
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        List<Elderly> list = elderlyService.listMine();
        List<Map<String, Object>> result = new ArrayList<>();
        if (list == null) {
            return result;
        }
        for (Elderly e : list) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", e.getId());
            item.put("name", e.getName());
            item.put("gender", genderLabel(e.getGender()));
            item.put("age", calcAge(e.getBirthDate()));
            item.put("phone", e.getPhone());
            item.put("address", e.getAddress());
            item.put("medicalHistory", e.getMedicalHistory());
            item.put("allergyHistory", e.getAllergyHistory());
            item.put("mobility", mobilityLabel(e.getMobility()));
            result.add(item);
        }
        return result;
    }

    private static String genderLabel(Integer gender) {
        if (gender == null) {
            return "未知";
        }
        return gender == 1 ? "男" : gender == 2 ? "女" : "未知";
    }

    private static String mobilityLabel(Integer mobility) {
        if (mobility == null) {
            return "未知";
        }
        return switch (mobility) {
            case 1 -> "自理";
            case 2 -> "半失能";
            case 3 -> "失能";
            default -> "未知";
        };
    }

    private static Integer calcAge(LocalDate birthDate) {
        if (birthDate == null) {
            return null;
        }
        return Period.between(birthDate, LocalDate.now()).getYears();
    }
}
