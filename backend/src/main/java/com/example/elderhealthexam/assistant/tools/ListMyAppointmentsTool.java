package com.example.elderhealthexam.assistant.tools;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.dto.AppointmentQuery;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.vo.AppointmentVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工具：查询当前用户的预约列表（最近 5 条）。
 * <p>复用 AppointmentService 的数据权限过滤，不绕过权限。</p>
 */
@Component
@RequiredArgsConstructor
public class ListMyAppointmentsTool implements Tool {

    private static final int LIMIT = 5;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AppointmentService appointmentService;

    @Override
    public String name() {
        return "listMyAppointments";
    }

    @Override
    public String description() {
        return "按当前登录用户的数据权限查询最近的预约列表（最多 5 条），可按状态过滤。返回预约单号、套餐、上门时间、状态、医生、老人姓名。";
    }

    @Override
    public String label() {
        return "正在查询您的预约";
    }

    @Override
    public String endLabel() {
        return "已查询您的预约";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("ELDER");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("type", "integer");
        status.put("description", "可选：预约状态 0-待派单，1-已派单，2-已接单，3-体检中，4-已完成，5-已取消");
        status.put("enum", List.of(0, 1, 2, 3, 4, 5));

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("status", status);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of());
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        Integer status = ToolArgs.getInt(args, "status");
        AppointmentQuery query = new AppointmentQuery();
        query.setCurrent(1L);
        query.setSize((long) LIMIT);
        query.setStatus(status);

        Page<AppointmentVO> page = appointmentService.pageAppointment(query);
        List<Map<String, Object>> result = new ArrayList<>();
        if (page == null || page.getRecords() == null) {
            return result;
        }
        for (AppointmentVO vo : page.getRecords()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", vo.getId());
            item.put("appointmentNo", vo.getAppointmentNo());
            item.put("packageName", vo.getPackageName());
            item.put("appointmentTime", vo.getAppointmentTime() == null ? null
                    : vo.getAppointmentTime().format(TIME_FORMAT));
            item.put("status", vo.getStatus());
            item.put("statusLabel", vo.getStatusLabel());
            item.put("doctorName", vo.getDoctorName());
            item.put("elderlyName", vo.getElderlyName());
            result.add(item);
        }
        return result;
    }
}
