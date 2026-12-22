package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.assistant.confirm.ConfirmationService;
import com.example.elderhealthexam.assistant.confirm.PendingConfirmation;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.vo.AppointmentVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工具：准备取消预约（仅 ELDER，仅待派单状态的本人预约）。
 */
@Component
@RequiredArgsConstructor
public class PrepareCancelAppointmentTool implements Tool {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AppointmentService appointmentService;
    private final ConfirmationService confirmationService;

    @Override
    public String name() {
        return "prepareCancelAppointment";
    }

    @Override
    public String description() {
        return "准备取消一条预约（不会立即取消）。只有状态为待派单的本人预约可以取消；"
                + "确认后系统会生成待确认卡片，用户点击确认后才会真正取消。";
    }

    @Override
    public String label() {
        return "正在校验取消预约信息";
    }

    @Override
    public String endLabel() {
        return "已生成取消预约待确认操作";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("ELDER");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        Map<String, Object> appointmentId = new LinkedHashMap<>();
        appointmentId.put("type", "integer");
        appointmentId.put("description", "要取消的预约单编号");
        properties.put("appointmentId", appointmentId);

        Map<String, Object> reason = new LinkedHashMap<>();
        reason.put("type", "string");
        reason.put("description", "可选，取消原因");
        properties.put("reason", reason);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("appointmentId"));
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        ToolArgs.requireRole(context, "ELDER");
        Long appointmentId = ToolArgs.getLong(args, "appointmentId");
        if (appointmentId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请提供要取消的预约单编号");
        }
        // getDetail 会校验预约归属，越权直接抛出业务错误
        AppointmentVO vo = appointmentService.getDetail(appointmentId);
        Integer status = vo.getStatus();
        if (Appointment.Status.PENDING_DISPATCH.getCode().equals(status)) {
            // 待派单可以取消
        } else if (Appointment.Status.DISPATCHED.getCode().equals(status)
                || Appointment.Status.ACCEPTED.getCode().equals(status)
                || Appointment.Status.EXAMINING.getCode().equals(status)) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "预约已派单或已接单，不能自行取消，请联系社区管理员");
        } else if (Appointment.Status.FINISHED.getCode().equals(status)
                || Appointment.Status.CANCELLED.getCode().equals(status)) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该预约已结束或已取消，不能重复操作");
        } else {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "当前预约状态不允许取消");
        }

        String reason = ToolArgs.getString(args, "reason");
        if (!StringUtils.hasText(reason)) {
            reason = "用户通过AI助手取消";
        }
        if (reason.length() > 255) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "取消原因不能超过 255 字");
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("appointmentNo", vo.getAppointmentNo());
        summary.put("elderlyName", vo.getElderlyName());
        summary.put("packageName", vo.getPackageName());
        summary.put("appointmentTime", vo.getAppointmentTime() == null ? null
                : vo.getAppointmentTime().format(TIME_FORMAT));
        summary.put("statusLabel", vo.getStatusLabel());
        summary.put("reason", reason);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reason", reason);

        PendingConfirmation pending = confirmationService.createPending(
                context.getUserId(), context.getConversationId(),
                ConfirmationService.ACTION_CANCEL_APPOINTMENT,
                appointmentId, null, payload, summary, "确认取消预约");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("confirmationId", pending.getConfirmationId());
        result.put("action", pending.getAction());
        result.put("title", pending.getTitle());
        result.put("summary", pending.getSummary());
        result.put("expiresAt", pending.getExpiresAt());
        return result;
    }
}
