package com.example.elderhealthexam.assistant.tools;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.assistant.confirm.ConfirmationService;
import com.example.elderhealthexam.assistant.confirm.PendingConfirmation;
import com.example.elderhealthexam.assistant.service.SlotAvailabilityService;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.AppointmentDTO;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.Elderly;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.ElderlyService;
import com.example.elderhealthexam.service.ExamPackageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 工具：生成待确认预约（唯一写前工具）。
 *
 * <p>只做业务校验并写入 Redis 待确认令牌，绝不直接写 appointment 表。
 * 用户点击确认卡片后由 ConfirmationService 完成真正创建。</p>
 */
@Component
@RequiredArgsConstructor
public class PrepareAppointmentTool implements Tool {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String PHONE_PATTERN = "^1[3-9]\\d{9}$";

    private final ElderlyService elderlyService;
    private final ExamPackageService examPackageService;
    private final AppointmentService appointmentService;
    private final SlotAvailabilityService slotAvailabilityService;
    private final ConfirmationService confirmationService;

    @Override
    public String name() {
        return "prepareAppointment";
    }

    @Override
    public String description() {
        return "校验预约信息并生成待确认预约（不会真正创建预约）。需要确认老人、套餐、上门时间；地址、联系人、电话缺失时会从老人档案补齐。"
                + "校验通过后返回确认令牌和预约摘要，必须由用户点击确认卡片后才会真正提交。";
    }

    @Override
    public String label() {
        return "正在校验预约信息";
    }

    @Override
    public String endLabel() {
        return "已生成待确认预约";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("ELDER");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();

        Map<String, Object> elderlyId = new LinkedHashMap<>();
        elderlyId.put("type", "integer");
        elderlyId.put("description", "老人档案编号；当前账号只有一个档案时可不传，有多个时必须先向用户确认");
        properties.put("elderlyId", elderlyId);

        Map<String, Object> packageId = new LinkedHashMap<>();
        packageId.put("type", "integer");
        packageId.put("description", "体检套餐编号");
        properties.put("packageId", packageId);

        Map<String, Object> appointmentTime = new LinkedHashMap<>();
        appointmentTime.put("type", "string");
        appointmentTime.put("description", "上门体检时间，格式 yyyy-MM-dd HH:mm:ss，必须晚于当前时间并落在可用班次内");
        properties.put("appointmentTime", appointmentTime);

        Map<String, Object> address = new LinkedHashMap<>();
        address.put("type", "string");
        address.put("description", "上门地址，可不传，默认使用老人档案地址");
        properties.put("address", address);

        Map<String, Object> contactName = new LinkedHashMap<>();
        contactName.put("type", "string");
        contactName.put("description", "联系人姓名，可不传，默认使用老人姓名");
        properties.put("contactName", contactName);

        Map<String, Object> contactPhone = new LinkedHashMap<>();
        contactPhone.put("type", "string");
        contactPhone.put("description", "联系电话，可不传，默认使用老人档案电话");
        properties.put("contactPhone", contactPhone);

        Map<String, Object> remark = new LinkedHashMap<>();
        remark.put("type", "string");
        remark.put("description", "备注，可选，最多 500 字");
        properties.put("remark", remark);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("packageId", "appointmentTime"));
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        ToolArgs.requireRole(context, "ELDER");
        Long packageId = ToolArgs.getLong(args, "packageId");
        if (packageId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请提供体检套餐编号");
        }
        String timeText = ToolArgs.getString(args, "appointmentTime");
        if (!StringUtils.hasText(timeText)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请提供上门体检时间");
        }
        LocalDateTime appointmentTime;
        try {
            appointmentTime = LocalDateTime.parse(timeText, TIME_FORMAT);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "预约时间格式应为 yyyy-MM-dd HH:mm:ss");
        }
        if (!appointmentTime.isAfter(LocalDateTime.now(ZONE))) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "上门体检时间必须晚于当前时间");
        }

        // 老人档案：身份只来自 ToolContext
        Elderly elderly = resolveElderly(context, ToolArgs.getLong(args, "elderlyId"));

        // 套餐必须存在且启用
        ExamPackage pkg = examPackageService.getById(packageId);
        if (pkg == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检套餐不存在");
        }
        if (pkg.getStatus() == null || pkg.getStatus() != 1) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该体检套餐已停用，无法预约");
        }

        // 同一老人同一时间不能已有未完成预约
        Long conflict = appointmentService.count(Wrappers.<Appointment>lambdaQuery()
                .eq(Appointment::getElderlyId, elderly.getId())
                .eq(Appointment::getAppointmentTime, appointmentTime)
                .notIn(Appointment::getStatus,
                        Appointment.Status.FINISHED.getCode(), Appointment.Status.CANCELLED.getCode()));
        if (conflict != null && conflict > 0) {
            throw new BusinessException(ResultCode.DATA_DUPLICATE, "该老人在同一时间已有一笔未完成的预约");
        }

        // 时间必须落在至少一个可用班次区间内
        if (!slotAvailabilityService.hasAvailableSlot(appointmentTime)) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该时间暂无可上门医护排班，请重新选择时间");
        }

        // 地址 / 联系人 / 电话缺失时从老人档案补齐
        String address = firstNonBlank(ToolArgs.getString(args, "address"), elderly.getAddress());
        String contactName = firstNonBlank(ToolArgs.getString(args, "contactName"), elderly.getName());
        String contactPhone = firstNonBlank(ToolArgs.getString(args, "contactPhone"), elderly.getPhone());
        if (!StringUtils.hasText(address)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "上门地址缺失，请补充上门地址");
        }
        if (!StringUtils.hasText(contactName)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "联系人缺失，请补充联系人姓名");
        }
        if (!StringUtils.hasText(contactPhone)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "联系电话缺失，请补充联系电话");
        }
        if (!contactPhone.matches(PHONE_PATTERN)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "联系电话格式不正确");
        }
        String remark = ToolArgs.getString(args, "remark");
        if (remark != null && remark.length() > 500) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "备注不能超过 500 字");
        }
        if (address.length() > 255) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "上门地址不能超过 255 字");
        }
        if (contactName.length() > 32) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "联系人不能超过 32 字");
        }

        AppointmentDTO dto = new AppointmentDTO();
        dto.setElderlyId(elderly.getId());
        dto.setPackageId(packageId);
        dto.setAppointmentTime(appointmentTime);
        dto.setAddress(address);
        dto.setContactName(contactName);
        dto.setContactPhone(contactPhone);
        dto.setRemark(remark);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("elderlyName", elderly.getName());
        summary.put("packageName", pkg.getPackageName());
        summary.put("appointmentTime", appointmentTime.format(TIME_FORMAT));
        summary.put("address", address);
        summary.put("contactName", contactName);
        summary.put("contactPhone", contactPhone);
        summary.put("price", pkg.getPrice());

        PendingConfirmation pending = confirmationService.createPending(
                context.getUserId(), context.getConversationId(),
                ConfirmationService.ACTION_CREATE_APPOINTMENT,
                null, dto, new LinkedHashMap<>(), summary, "确认预约");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("confirmationId", pending.getConfirmationId());
        result.put("action", pending.getAction());
        result.put("title", pending.getTitle());
        result.put("summary", pending.getSummary());
        result.put("expiresAt", pending.getExpiresAt());
        return result;
    }

    /**
     * 解析并校验老人档案归属。
     */
    private Elderly resolveElderly(ToolContext context, Long elderlyId) {
        if (elderlyId == null) {
            List<Elderly> mine = elderlyService.listMine();
            if (mine == null || mine.isEmpty()) {
                throw new BusinessException(ResultCode.DATA_NOT_EXIST, "您还没有老人档案，请先完善档案信息后再预约");
            }
            if (mine.size() > 1) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR,
                        "您名下有多个老人档案，请先确认本次为哪一位老人预约（可提供老人姓名或档案编号）");
            }
            return mine.get(0);
        }
        Elderly elderly = elderlyService.getById(elderlyId);
        if (elderly == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "老人档案不存在");
        }
        if (context.getUserId() == null || !Objects.equals(elderly.getUserId(), context.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只能为本人或本人名下的老人预约");
        }
        return elderly;
    }

    private String firstNonBlank(String first, String fallback) {
        return StringUtils.hasText(first) ? first : fallback;
    }
}
