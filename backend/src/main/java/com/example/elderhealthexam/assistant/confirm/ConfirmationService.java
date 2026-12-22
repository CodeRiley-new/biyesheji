package com.example.elderhealthexam.assistant.confirm;

import com.example.elderhealthexam.assistant.config.AssistantProperties;
import com.example.elderhealthexam.assistant.service.SlotAvailabilityService;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.AppointmentDTO;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.DoctorSchedule;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.DoctorScheduleService;
import com.example.elderhealthexam.service.ExamPackageService;
import com.example.elderhealthexam.service.UserService;
import com.example.elderhealthexam.utils.SecurityUtils;
import com.example.elderhealthexam.vo.AppointmentVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 统一两阶段确认服务。
 *
 * <p>第一阶段由 prepare 系列工具生成待确认动作并写入 Redis；第二阶段由用户点击确认卡片后
 * 调用 {@link #confirm(String)} 完成角色校验、扣减令牌并真正执行业务动作。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConfirmationService {

    /** Redis 中确认令牌 key 前缀：assistant:confirm:{userId}:{confirmationId} */
    public static final String KEY_PREFIX = "assistant:confirm:";

    /** 动作类型：创建预约 */
    public static final String ACTION_CREATE_APPOINTMENT = "CREATE_APPOINTMENT";
    /** 动作类型：取消预约 */
    public static final String ACTION_CANCEL_APPOINTMENT = "CANCEL_APPOINTMENT";
    /** 动作类型：修改预约 */
    public static final String ACTION_MODIFY_APPOINTMENT = "MODIFY_APPOINTMENT";
    /** 动作类型：派单 / 改派 */
    public static final String ACTION_DISPATCH_APPOINTMENT = "DISPATCH_APPOINTMENT";

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final ConfirmationTokenStore tokenStore;
    private final ObjectMapper objectMapper;
    private final AssistantProperties properties;
    private final AppointmentService appointmentService;
    private final ExamPackageService examPackageService;
    private final SlotAvailabilityService slotAvailabilityService;
    private final UserService userService;
    private final DoctorScheduleService doctorScheduleService;

    /**
     * 生成待确认动作并写入 Redis（不执行业务写操作）。
     */
    public PendingConfirmation createPending(Long userId, Long conversationId, String action,
                                             Long targetId, AppointmentDTO dto,
                                             Map<String, Object> payload, Map<String, Object> summary,
                                             String title) {
        if (userId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "当前用户不能为空");
        }
        if (!StringUtils.hasText(action)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "待确认动作类型不能为空");
        }
        String confirmationId = UUID.randomUUID().toString();
        LocalDateTime expires = LocalDateTime.now(ZONE).plus(properties.getConfirmationTtl());

        PendingConfirmation pending = new PendingConfirmation();
        pending.setConfirmationId(confirmationId);
        pending.setUserId(userId);
        pending.setConversationId(conversationId);
        pending.setAction(action);
        pending.setTargetId(targetId);
        pending.setDto(dto);
        pending.setPayload(payload);
        pending.setSummary(summary);
        pending.setTitle(title);
        pending.setExpiresAt(expires.format(TIME_FORMAT));

        String json;
        try {
            json = objectMapper.writeValueAsString(pending);
        } catch (Exception e) {
            log.error("序列化待确认动作失败: {}", e.getClass().getSimpleName());
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "确认服务暂不可用，请稍后重试");
        }
        // key 按当前用户隔离，其他用户无法消费或删除该令牌
        tokenStore.store(buildKey(userId, confirmationId), json, properties.getConfirmationTtl());
        return pending;
    }

    /**
     * 确认并执行待确认动作。
     *
     * <p>令牌按当前登录用户 ID 拼 key 后原子取出并删除，因此其他用户无法消费；
     * 同一 confirmationId 只有第一次能成功执行。若后续业务校验失败，令牌已消费，
     * 用户需要重新发起操作（不自动重试）。</p>
     */
    public Map<String, Object> confirm(String confirmationId) {
        if (!StringUtils.hasText(confirmationId)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "确认标识不能为空");
        }
        SysUser user = SecurityUtils.requireCurrentUser();
        Long currentUserId = user.getId();
        String currentRole = user.getRole();

        String json = tokenStore.take(buildKey(currentUserId, confirmationId));
        if (!StringUtils.hasText(json)) {
            throw invalidConfirmation();
        }

        PendingConfirmation pending;
        try {
            pending = objectMapper.readValue(json, PendingConfirmation.class);
        } catch (Exception e) {
            log.warn("解析待确认动作失败: {}", e.getClass().getSimpleName());
            throw invalidConfirmation();
        }
        if (pending == null || !Objects.equals(pending.getUserId(), currentUserId)) {
            throw invalidConfirmation();
        }
        String action = pending.getAction();
        if (!StringUtils.hasText(action)) {
            throw invalidConfirmation();
        }

        switch (action) {
            case ACTION_CREATE_APPOINTMENT:
                requireRole(currentRole, SecurityUtils.ROLE_ELDER);
                return executeCreate(pending);
            case ACTION_CANCEL_APPOINTMENT:
                requireRole(currentRole, SecurityUtils.ROLE_ELDER);
                return executeCancel(pending);
            case ACTION_MODIFY_APPOINTMENT:
                requireRole(currentRole, SecurityUtils.ROLE_ELDER);
                return executeModify(pending);
            case ACTION_DISPATCH_APPOINTMENT:
                requireRole(currentRole, SecurityUtils.ROLE_COMMUNITY_ADMIN, SecurityUtils.ROLE_SYS_ADMIN);
                return executeDispatch(pending);
            default:
                throw invalidConfirmation();
        }
    }

    private Map<String, Object> executeCreate(PendingConfirmation pending) {
        AppointmentDTO dto = pending.getDto();
        if (dto == null) {
            throw invalidConfirmation();
        }
        // 再次校验预约时间是否仍有可用班次
        if (!slotAvailabilityService.hasAvailableSlot(dto.getAppointmentTime())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该时间暂无可上门医护排班，请重新选择时间");
        }
        // 复用现有预约服务完成最终校验与落库（状态机、数据权限、日志全部沿用）
        Long appointmentId = appointmentService.createAppointment(dto);
        Appointment appointment = appointmentService.getById(appointmentId);
        ExamPackage pkg = dto.getPackageId() == null ? null : examPackageService.getById(dto.getPackageId());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("action", ACTION_CREATE_APPOINTMENT);
        result.put("appointmentId", appointmentId);
        result.put("appointmentNo", appointment == null ? null : appointment.getAppointmentNo());
        result.put("packageName", pkg == null ? null : pkg.getPackageName());
        result.put("appointmentTime", formatTime(dto.getAppointmentTime()));
        result.put("message", "预约成功");
        return result;
    }

    private Map<String, Object> executeCancel(PendingConfirmation pending) {
        Long targetId = pending.getTargetId();
        if (targetId == null) {
            throw invalidConfirmation();
        }
        String reason = payloadString(pending, "reason");
        if (!StringUtils.hasText(reason)) {
            reason = "用户通过AI助手取消";
        }
        // getDetail 再次校验归属；cancelAppointment 再次校验状态与权限
        AppointmentVO before = appointmentService.getDetail(targetId);
        appointmentService.cancelAppointment(targetId, reason);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("action", ACTION_CANCEL_APPOINTMENT);
        result.put("appointmentId", targetId);
        result.put("appointmentNo", before.getAppointmentNo());
        result.put("elderlyName", before.getElderlyName());
        result.put("packageName", before.getPackageName());
        result.put("appointmentTime", formatTime(before.getAppointmentTime()));
        result.put("status", Appointment.Status.CANCELLED.getCode());
        result.put("statusLabel", Appointment.Status.CANCELLED.getDesc());
        result.put("message", "预约已取消");
        return result;
    }

    private Map<String, Object> executeModify(PendingConfirmation pending) {
        AppointmentDTO dto = pending.getDto();
        if (dto == null || dto.getId() == null) {
            throw invalidConfirmation();
        }
        // 再次校验归属与当前状态
        AppointmentVO original = appointmentService.getDetail(dto.getId());
        if (!Objects.equals(dto.getAppointmentTime(), original.getAppointmentTime())
                && !slotAvailabilityService.hasAvailableSlot(dto.getAppointmentTime())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该时间暂无可上门医护排班，请重新选择时间");
        }
        // updateAppointment 内部再次校验待派单状态、归属、时间、套餐
        appointmentService.updateAppointment(dto);
        AppointmentVO updated = appointmentService.getDetail(dto.getId());
        String appointmentNo = updated != null ? updated.getAppointmentNo() : original.getAppointmentNo();
        String packageName = updated != null ? updated.getPackageName() : original.getPackageName();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("action", ACTION_MODIFY_APPOINTMENT);
        result.put("appointmentId", dto.getId());
        result.put("appointmentNo", appointmentNo);
        result.put("packageName", packageName);
        result.put("appointmentTime", formatTime(dto.getAppointmentTime()));
        result.put("message", "预约已修改");
        return result;
    }

    private Map<String, Object> executeDispatch(PendingConfirmation pending) {
        Long targetId = pending.getTargetId();
        Long doctorId = payloadLong(pending, "doctorId");
        if (targetId == null || doctorId == null) {
            throw invalidConfirmation();
        }
        AppointmentVO appointment = appointmentService.getDetail(targetId);
        Integer status = appointment.getStatus();
        boolean canDispatch = Appointment.Status.PENDING_DISPATCH.getCode().equals(status)
                || Appointment.Status.DISPATCHED.getCode().equals(status);
        if (!canDispatch) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "当前预约状态为「" + appointment.getStatusLabel() + "」，不允许派单或改派");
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
                    "该医护人员在预约时间没有可接单的排班（未排班 / 不在班次内 / 名额已满）");
        }

        boolean reassign = Appointment.Status.DISPATCHED.getCode().equals(status);
        // dispatch 内部会再次校验排班与名额，并发满载时抛出业务异常
        appointmentService.dispatch(targetId, doctorId);
        Appointment after = appointmentService.getById(targetId);
        String doctorName = StringUtils.hasText(doctor.getRealName()) ? doctor.getRealName() : doctor.getUsername();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("action", ACTION_DISPATCH_APPOINTMENT);
        result.put("appointmentId", targetId);
        result.put("appointmentNo", after == null ? appointment.getAppointmentNo() : after.getAppointmentNo());
        result.put("doctorId", doctorId);
        result.put("doctorName", doctorName);
        result.put("status", Appointment.Status.DISPATCHED.getCode());
        result.put("statusLabel", Appointment.Status.DISPATCHED.getDesc());
        result.put("message", reassign ? "改派成功" : "派单成功");
        return result;
    }

    private void requireRole(String currentRole, String... allowed) {
        for (String role : allowed) {
            if (role.equals(currentRole)) {
                return;
            }
        }
        throw new BusinessException(ResultCode.FORBIDDEN, "当前账号无权执行该操作");
    }

    private BusinessException invalidConfirmation() {
        return new BusinessException(ResultCode.BUSINESS_ERROR, "确认已失效，请重新发起操作");
    }

    private String buildKey(Long userId, String confirmationId) {
        return KEY_PREFIX + userId + ":" + confirmationId;
    }

    private String payloadString(PendingConfirmation pending, String key) {
        if (pending.getPayload() == null) {
            return null;
        }
        Object value = pending.getPayload().get(key);
        return value == null ? null : String.valueOf(value);
    }

    private Long payloadLong(PendingConfirmation pending, String key) {
        if (pending.getPayload() == null) {
            return null;
        }
        Object value = pending.getPayload().get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String formatTime(LocalDateTime time) {
        return time == null ? null : time.format(TIME_FORMAT);
    }
}
