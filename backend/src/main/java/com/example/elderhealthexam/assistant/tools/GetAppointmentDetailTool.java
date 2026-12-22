package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.entity.AppointmentLog;
import com.example.elderhealthexam.service.AppointmentLogService;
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
 * 工具：查询预约详情与状态日志。
 * <p>通过 AppointmentService.getDetail 的归属校验，越权会返回业务错误。</p>
 */
@Component
@RequiredArgsConstructor
public class GetAppointmentDetailTool implements Tool {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AppointmentService appointmentService;
    private final AppointmentLogService appointmentLogService;

    @Override
    public String name() {
        return "getAppointmentDetail";
    }

    @Override
    public String description() {
        return "根据预约编号查询当前用户有权查看的预约详情和状态流转日志。";
    }

    @Override
    public String label() {
        return "正在查询预约详情";
    }

    @Override
    public String endLabel() {
        return "已查询预约详情";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("ELDER", "COMMUNITY_ADMIN", "SYS_ADMIN");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> appointmentId = new LinkedHashMap<>();
        appointmentId.put("type", "integer");
        appointmentId.put("description", "预约单编号");

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("appointmentId", appointmentId);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("appointmentId"));
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        ToolArgs.requireRole(context, "ELDER", "COMMUNITY_ADMIN", "SYS_ADMIN");
        Long appointmentId = ToolArgs.getLong(args, "appointmentId");
        if (appointmentId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请提供预约单编号");
        }
        AppointmentVO vo = appointmentService.getDetail(appointmentId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", vo.getId());
        result.put("appointmentNo", vo.getAppointmentNo());
        result.put("elderlyName", vo.getElderlyName());
        result.put("packageName", vo.getPackageName());
        result.put("appointmentTime", vo.getAppointmentTime() == null ? null
                : vo.getAppointmentTime().format(TIME_FORMAT));
        result.put("address", vo.getAddress());
        result.put("contactName", vo.getContactName());
        result.put("contactPhone", vo.getContactPhone());
        result.put("status", vo.getStatus());
        result.put("statusLabel", vo.getStatusLabel());
        result.put("doctorName", vo.getDoctorName());
        result.put("remark", vo.getRemark());

        List<Map<String, Object>> logs = new ArrayList<>();
        List<AppointmentLog> logList = appointmentLogService.listByAppointment(appointmentId);
        if (logList != null) {
            for (AppointmentLog log : logList) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("action", log.getAction());
                item.put("fromStatus", log.getFromStatus());
                item.put("toStatus", log.getToStatus());
                item.put("remark", log.getRemark());
                item.put("operatorName", log.getOperatorName());
                item.put("operatorRole", log.getOperatorRole());
                item.put("createTime", log.getCreateTime() == null ? null
                        : log.getCreateTime().format(TIME_FORMAT));
                logs.add(item);
            }
        }
        result.put("logs", logs);
        return result;
    }
}
