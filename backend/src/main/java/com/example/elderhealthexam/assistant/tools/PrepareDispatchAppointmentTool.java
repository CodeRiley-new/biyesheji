package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.assistant.confirm.ConfirmationService;
import com.example.elderhealthexam.assistant.confirm.PendingConfirmation;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.DoctorSchedule;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.DoctorScheduleService;
import com.example.elderhealthexam.service.UserService;
import com.example.elderhealthexam.utils.SecurityUtils;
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
 * 工具：准备派单或改派（仅管理员，不直接调用 dispatch）。
 */
@Component
@RequiredArgsConstructor
public class PrepareDispatchAppointmentTool implements Tool {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final AppointmentService appointmentService;
    private final UserService userService;
    private final DoctorScheduleService doctorScheduleService;
    private final ConfirmationService confirmationService;

    @Override
    public String name() {
        return "prepareDispatchAppointment";
    }

    @Override
    public String description() {
        return "准备给预约派单或改派医生（不会立即派单）。需要预约单编号和医生编号；"
                + "系统会校验医生状态与该时间可用排班，确认后生成待确认卡片，管理员点击确认后才会真正派单。";
    }

    @Override
    public String label() {
        return "正在校验派单信息";
    }

    @Override
    public String endLabel() {
        return "已生成派单待确认操作";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("COMMUNITY_ADMIN", "SYS_ADMIN");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        Map<String, Object> appointmentId = new LinkedHashMap<>();
        appointmentId.put("type", "integer");
        appointmentId.put("description", "预约单编号");
        properties.put("appointmentId", appointmentId);

        Map<String, Object> doctorId = new LinkedHashMap<>();
        doctorId.put("type", "integer");
        doctorId.put("description", "要派单的医生账号编号");
        properties.put("doctorId", doctorId);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("appointmentId", "doctorId"));
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        ToolArgs.requireRole(context, "COMMUNITY_ADMIN", "SYS_ADMIN");
        Long appointmentId = ToolArgs.getLong(args, "appointmentId");
        Long doctorId = ToolArgs.getLong(args, "doctorId");
        if (appointmentId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请提供预约单编号");
        }
        if (doctorId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请提供医生编号");
        }

        AppointmentVO appointment = appointmentService.getDetail(appointmentId);
        Integer status = appointment.getStatus();
        boolean canDispatch = Appointment.Status.PENDING_DISPATCH.getCode().equals(status)
                || Appointment.Status.DISPATCHED.getCode().equals(status);
        if (!canDispatch) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "当前预约状态为「" + appointment.getStatusLabel() + "」，不允许派单或改派");
        }
        if (appointment.getAppointmentTime() == null) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "预约单缺少上门时间，无法派单");
        }

        SysUser doctor = userService.getById(doctorId);
        if (doctor == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "医护人员不存在");
        }
        if (!SecurityUtils.ROLE_DOCTOR.equals(doctor.getRole())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "所选用户不是医护人员");
        }
        if (doctor.getStatus() != null && doctor.getStatus() == 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该医护人员账号已禁用，无法派单");
        }

        DoctorSchedule schedule = doctorScheduleService.findAvailableSchedule(doctorId, appointment.getAppointmentTime());
        if (schedule == null) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "该医生在预约时间没有可接单的排班（未排班 / 不在班次内 / 名额已满），请更换医生");
        }
        int max = schedule.getMaxAppointments() == null ? 0 : schedule.getMaxAppointments();
        int booked = schedule.getBookedCount() == null ? 0 : schedule.getBookedCount();
        boolean reassign = Appointment.Status.DISPATCHED.getCode().equals(status);
        String doctorName = StringUtils.hasText(doctor.getRealName()) ? doctor.getRealName() : doctor.getUsername();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("appointmentId", appointmentId);
        summary.put("appointmentNo", appointment.getAppointmentNo());
        summary.put("elderlyName", appointment.getElderlyName());
        summary.put("appointmentTime", appointment.getAppointmentTime().format(TIME_FORMAT));
        summary.put("oldDoctorName", StringUtils.hasText(appointment.getDoctorName())
                ? appointment.getDoctorName() : "（未派单）");
        summary.put("doctorId", doctorId);
        summary.put("newDoctorName", doctorName);
        summary.put("scheduleDate", schedule.getScheduleDate() == null ? null
                : schedule.getScheduleDate().format(DateTimeFormatter.ISO_LOCAL_DATE));
        summary.put("scheduleStart", schedule.getStartTime() == null ? null
                : schedule.getStartTime().format(CLOCK_FORMAT));
        summary.put("scheduleEnd", schedule.getEndTime() == null ? null
                : schedule.getEndTime().format(CLOCK_FORMAT));
        summary.put("remaining", Math.max(0, max - booked));
        summary.put("reassign", reassign);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("doctorId", doctorId);

        PendingConfirmation pending = confirmationService.createPending(
                context.getUserId(), context.getConversationId(),
                ConfirmationService.ACTION_DISPATCH_APPOINTMENT,
                appointmentId, null, payload, summary, reassign ? "确认改派" : "确认派单");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("confirmationId", pending.getConfirmationId());
        result.put("action", pending.getAction());
        result.put("title", pending.getTitle());
        result.put("summary", pending.getSummary());
        result.put("expiresAt", pending.getExpiresAt());
        return result;
    }
}
