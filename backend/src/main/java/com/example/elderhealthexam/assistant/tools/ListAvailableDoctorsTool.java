package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.DoctorScheduleService;
import com.example.elderhealthexam.service.UserService;
import com.example.elderhealthexam.vo.AppointmentVO;
import com.example.elderhealthexam.vo.DoctorScheduleVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工具：管理员查询某条预约时间可接单的医生。
 */
@Component
@RequiredArgsConstructor
public class ListAvailableDoctorsTool implements Tool {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final AppointmentService appointmentService;
    private final DoctorScheduleService doctorScheduleService;
    private final UserService userService;

    @Override
    public String name() {
        return "listAvailableDoctors";
    }

    @Override
    public String description() {
        return "根据预约单编号查询该预约时间可接单的医生，返回医生编号、姓名、可接单时间段和剩余名额，最多 10 位。";
    }

    @Override
    public String label() {
        return "正在查询可接单医生";
    }

    @Override
    public String endLabel() {
        return "已查询可接单医生";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("COMMUNITY_ADMIN", "SYS_ADMIN");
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
        ToolArgs.requireRole(context, "COMMUNITY_ADMIN", "SYS_ADMIN");
        Long appointmentId = ToolArgs.getLong(args, "appointmentId");
        if (appointmentId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请提供预约单编号");
        }
        AppointmentVO appointment = appointmentService.getDetail(appointmentId);
        Integer status = appointment.getStatus();
        if (!Appointment.Status.PENDING_DISPATCH.getCode().equals(status)
                && !Appointment.Status.DISPATCHED.getCode().equals(status)) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "当前预约状态为「" + appointment.getStatusLabel() + "」，不能查询可派单医生");
        }
        if (appointment.getAppointmentTime() == null) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "预约单缺少上门时间，无法查询排班");
        }
        LocalDate date = appointment.getAppointmentTime().toLocalDate();
        LocalTime time = appointment.getAppointmentTime().toLocalTime();

        List<DoctorScheduleVO> schedules = doctorScheduleService.listByDate(date, null, true);
        List<SysUser> doctors = userService.listDoctors();
        Map<Long, SysUser> doctorById = new LinkedHashMap<>();
        if (doctors != null) {
            for (SysUser doctor : doctors) {
                if (doctor != null && doctor.getId() != null) {
                    doctorById.put(doctor.getId(), doctor);
                }
            }
        }

        Map<Long, Map<String, Object>> matchedByDoctor = new LinkedHashMap<>();
        if (schedules != null) {
            for (DoctorScheduleVO schedule : schedules) {
                if (schedule == null || schedule.getDoctorId() == null
                        || schedule.getStartTime() == null || schedule.getEndTime() == null) {
                    continue;
                }
                SysUser doctor = doctorById.get(schedule.getDoctorId());
                if (doctor == null) {
                    continue;
                }
                if (time.isBefore(schedule.getStartTime()) || time.isAfter(schedule.getEndTime())) {
                    continue;
                }
                if (matchedByDoctor.containsKey(doctor.getId())) {
                    continue;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("doctorId", doctor.getId());
                item.put("doctorName", StringUtils.hasText(doctor.getRealName())
                        ? doctor.getRealName() : doctor.getUsername());
                item.put("date", schedule.getScheduleDate() == null ? null : schedule.getScheduleDate().format(DATE_FORMAT));
                item.put("startTime", schedule.getStartTime().format(TIME_FORMAT));
                item.put("endTime", schedule.getEndTime().format(TIME_FORMAT));
                item.put("remaining", schedule.getRemaining() == null ? 0 : schedule.getRemaining());
                matchedByDoctor.put(doctor.getId(), item);
                if (matchedByDoctor.size() >= 10) {
                    break;
                }
            }
        }

        List<Map<String, Object>> resultList = new ArrayList<>(matchedByDoctor.values());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("appointmentId", appointmentId);
        result.put("appointmentTime", appointment.getAppointmentTime().format(
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        result.put("doctors", resultList);
        result.put("message", resultList.isEmpty() ? "该时间暂无可接单的医生" : "已找到可接单医生");
        return result;
    }
}
