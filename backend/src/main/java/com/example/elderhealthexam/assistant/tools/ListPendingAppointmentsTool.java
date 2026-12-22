package com.example.elderhealthexam.assistant.tools;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.AppointmentQuery;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.vo.AppointmentVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工具：管理员查询待派单预约（最多 10 条）。
 */
@Component
@RequiredArgsConstructor
public class ListPendingAppointmentsTool implements Tool {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;

    private final AppointmentService appointmentService;

    @Override
    public String name() {
        return "listPendingAppointments";
    }

    @Override
    public String description() {
        return "分页查询待派单预约（最多 10 条），可按上门日期范围过滤。返回预约编号、老人、套餐、上门时间、地址、联系人和状态。";
    }

    @Override
    public String label() {
        return "正在查询待派单预约";
    }

    @Override
    public String endLabel() {
        return "已查询待派单预约";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("COMMUNITY_ADMIN", "SYS_ADMIN");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        Map<String, Object> dateFrom = new LinkedHashMap<>();
        dateFrom.put("type", "string");
        dateFrom.put("description", "可选，开始日期 yyyy-MM-dd");
        properties.put("dateFrom", dateFrom);

        Map<String, Object> dateTo = new LinkedHashMap<>();
        dateTo.put("type", "string");
        dateTo.put("description", "可选，结束日期 yyyy-MM-dd");
        properties.put("dateTo", dateTo);

        Map<String, Object> pageSize = new LinkedHashMap<>();
        pageSize.put("type", "integer");
        pageSize.put("description", "可选，每页条数，默认 10，最大 10");
        properties.put("pageSize", pageSize);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of());
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        ToolArgs.requireRole(context, "COMMUNITY_ADMIN", "SYS_ADMIN");
        LocalDate from = parseDate(ToolArgs.getString(args, "dateFrom"), "dateFrom");
        LocalDate to = parseDate(ToolArgs.getString(args, "dateTo"), "dateTo");
        if (from != null && to != null && to.isBefore(from)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "结束日期不能早于开始日期");
        }
        Integer requestedSize = ToolArgs.getInt(args, "pageSize");
        int size = requestedSize == null ? 10 : Math.max(1, Math.min(10, requestedSize));

        AppointmentQuery query = new AppointmentQuery();
        query.setCurrent(1L);
        query.setSize((long) size);
        query.setStatus(Appointment.Status.PENDING_DISPATCH.getCode());
        query.setStartDate(from);
        query.setEndDate(to);

        Page<AppointmentVO> page = appointmentService.pageAppointment(query);
        List<Map<String, Object>> result = new ArrayList<>();
        if (page == null || page.getRecords() == null) {
            return result;
        }
        for (AppointmentVO vo : page.getRecords()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", vo.getId());
            item.put("appointmentNo", vo.getAppointmentNo());
            item.put("elderlyName", vo.getElderlyName());
            item.put("packageName", vo.getPackageName());
            item.put("appointmentTime", vo.getAppointmentTime() == null ? null
                    : vo.getAppointmentTime().format(TIME_FORMAT));
            item.put("address", vo.getAddress());
            item.put("contactName", vo.getContactName());
            item.put("contactPhone", vo.getContactPhone());
            item.put("status", vo.getStatus());
            item.put("statusLabel", vo.getStatusLabel());
            result.add(item);
        }
        return result;
    }

    private LocalDate parseDate(String text, String field) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim(), DATE_FORMAT);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "参数 " + field + " 格式应为 yyyy-MM-dd");
        }
    }
}
