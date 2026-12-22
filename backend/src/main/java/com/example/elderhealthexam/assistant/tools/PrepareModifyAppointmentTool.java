package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.assistant.confirm.ConfirmationService;
import com.example.elderhealthexam.assistant.confirm.PendingConfirmation;
import com.example.elderhealthexam.assistant.service.SlotAvailabilityService;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.AppointmentDTO;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.ExamPackageService;
import com.example.elderhealthexam.vo.AppointmentVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 工具：准备修改预约（仅 ELDER，仅待派单状态的本人预约）。
 */
@Component
@RequiredArgsConstructor
public class PrepareModifyAppointmentTool implements Tool {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String PHONE_PATTERN = "^1[3-9]\\d{9}$";

    private final AppointmentService appointmentService;
    private final ExamPackageService examPackageService;
    private final SlotAvailabilityService slotAvailabilityService;
    private final ConfirmationService confirmationService;

    @Override
    public String name() {
        return "prepareModifyAppointment";
    }

    @Override
    public String description() {
        return "准备修改一条预约（不会立即修改）。只有状态为待派单的本人预约可以修改；"
                + "可修改套餐、上门时间、地址、联系人、联系电话和备注，未提供的字段沿用原值。"
                + "确认后系统会生成待确认卡片，用户点击确认后才会真正修改。";
    }

    @Override
    public String label() {
        return "正在校验修改预约信息";
    }

    @Override
    public String endLabel() {
        return "已生成修改预约待确认操作";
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
        appointmentId.put("description", "要修改的预约单编号");
        properties.put("appointmentId", appointmentId);

        Map<String, Object> packageId = new LinkedHashMap<>();
        packageId.put("type", "integer");
        packageId.put("description", "可选，新的体检套餐编号");
        properties.put("packageId", packageId);

        Map<String, Object> appointmentTime = new LinkedHashMap<>();
        appointmentTime.put("type", "string");
        appointmentTime.put("description", "可选，新的上门时间，格式 yyyy-MM-dd HH:mm:ss");
        properties.put("appointmentTime", appointmentTime);

        Map<String, Object> address = new LinkedHashMap<>();
        address.put("type", "string");
        address.put("description", "可选，新的上门地址");
        properties.put("address", address);

        Map<String, Object> contactName = new LinkedHashMap<>();
        contactName.put("type", "string");
        contactName.put("description", "可选，新的联系人姓名");
        properties.put("contactName", contactName);

        Map<String, Object> contactPhone = new LinkedHashMap<>();
        contactPhone.put("type", "string");
        contactPhone.put("description", "可选，新的联系电话");
        properties.put("contactPhone", contactPhone);

        Map<String, Object> remark = new LinkedHashMap<>();
        remark.put("type", "string");
        remark.put("description", "可选，新的备注，最多 500 字");
        properties.put("remark", remark);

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
            throw new BusinessException(ResultCode.PARAM_ERROR, "请提供要修改的预约单编号");
        }
        // getDetail 校验归属；只允许修改待派单预约
        AppointmentVO original = appointmentService.getDetail(appointmentId);
        if (!Appointment.Status.PENDING_DISPATCH.getCode().equals(original.getStatus())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "当前状态为「" + original.getStatusLabel() + "」，只有待派单的预约可以修改");
        }

        // 套餐：不传则沿用原套餐
        Long packageIdArg = ToolArgs.getLong(args, "packageId");
        Long newPackageId = packageIdArg != null ? packageIdArg : original.getPackageId();
        if (newPackageId == null) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "原预约缺少体检套餐信息，无法修改，请联系社区管理员");
        }
        String newPackageName = original.getPackageName();
        boolean packageChanged = packageIdArg != null && !Objects.equals(packageIdArg, original.getPackageId());
        if (packageChanged) {
            ExamPackage pkg = examPackageService.getById(packageIdArg);
            if (pkg == null) {
                throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检套餐不存在");
            }
            if (pkg.getStatus() == null || pkg.getStatus() != 1) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR, "该体检套餐已停用，无法预约");
            }
            newPackageName = pkg.getPackageName();
        }

        // 时间：不传则沿用原时间；修改时间必须晚于当前且仍有可用班次
        String timeText = ToolArgs.getString(args, "appointmentTime");
        LocalDateTime newTime = original.getAppointmentTime();
        if (timeText != null) {
            try {
                newTime = LocalDateTime.parse(timeText, TIME_FORMAT);
            } catch (DateTimeParseException e) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "预约时间格式应为 yyyy-MM-dd HH:mm:ss");
            }
            if (!newTime.isAfter(LocalDateTime.now(ZONE))) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "上门体检时间必须晚于当前时间");
            }
            if (!slotAvailabilityService.hasAvailableSlot(newTime)) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR, "该时间暂无可上门医护排班，请重新查询可预约时段");
            }
        }
        if (newTime == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "预约时间不能为空");
        }

        String newAddress = args != null && args.containsKey("address")
                ? ToolArgs.getString(args, "address") : original.getAddress();
        String newContactName = args != null && args.containsKey("contactName")
                ? ToolArgs.getString(args, "contactName") : original.getContactName();
        String newContactPhone = args != null && args.containsKey("contactPhone")
                ? ToolArgs.getString(args, "contactPhone") : original.getContactPhone();
        boolean remarkProvided = args != null && args.containsKey("remark");
        String newRemark = remarkProvided ? ToolArgs.getString(args, "remark") : original.getRemark();

        if (!StringUtils.hasText(newAddress)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "上门地址不能为空");
        }
        if (newAddress.length() > 255) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "上门地址不能超过 255 字");
        }
        if (!StringUtils.hasText(newContactName)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "联系人不能为空");
        }
        if (newContactName.length() > 32) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "联系人不能超过 32 字");
        }
        if (!StringUtils.hasText(newContactPhone)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "联系电话不能为空");
        }
        if (!newContactPhone.matches(PHONE_PATTERN)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "联系电话格式不正确");
        }
        if (newRemark != null && newRemark.length() > 500) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "备注不能超过 500 字");
        }

        List<Map<String, Object>> changes = new ArrayList<>();
        if (packageChanged) {
            addChange(changes, "套餐", original.getPackageName(), newPackageName);
        }
        if (!Objects.equals(original.getAppointmentTime(), newTime)) {
            addChange(changes, "预约时间", formatTime(original.getAppointmentTime()), formatTime(newTime));
        }
        if (!Objects.equals(original.getAddress(), newAddress)) {
            addChange(changes, "地址", original.getAddress(), newAddress);
        }
        if (!Objects.equals(original.getContactName(), newContactName)) {
            addChange(changes, "联系人", original.getContactName(), newContactName);
        }
        if (!Objects.equals(original.getContactPhone(), newContactPhone)) {
            addChange(changes, "电话", original.getContactPhone(), newContactPhone);
        }
        if (!Objects.equals(original.getRemark(), newRemark)) {
            addChange(changes, "备注", original.getRemark(), newRemark == null ? "（空）" : newRemark);
        }
        if (changes.isEmpty()) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "没有检测到需要修改的内容");
        }

        // 合并原字段，提交完整 DTO，避免只提交单个字段导致其他字段丢失
        AppointmentDTO dto = new AppointmentDTO();
        dto.setId(appointmentId);
        dto.setElderlyId(original.getElderlyId());
        dto.setPackageId(newPackageId);
        dto.setAppointmentTime(newTime);
        dto.setAddress(newAddress);
        dto.setContactName(newContactName);
        dto.setContactPhone(newContactPhone);
        dto.setRemark(newRemark);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("appointmentId", appointmentId);
        summary.put("appointmentNo", original.getAppointmentNo());
        summary.put("elderlyName", original.getElderlyName());
        summary.put("packageName", newPackageName);
        summary.put("appointmentTime", formatTime(newTime));
        summary.put("changes", changes);

        PendingConfirmation pending = confirmationService.createPending(
                context.getUserId(), context.getConversationId(),
                ConfirmationService.ACTION_MODIFY_APPOINTMENT,
                appointmentId, dto, new LinkedHashMap<>(), summary, "确认修改预约");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("confirmationId", pending.getConfirmationId());
        result.put("action", pending.getAction());
        result.put("title", pending.getTitle());
        result.put("summary", pending.getSummary());
        result.put("expiresAt", pending.getExpiresAt());
        return result;
    }

    private void addChange(List<Map<String, Object>> changes, String field, String before, String after) {
        Map<String, Object> change = new LinkedHashMap<>();
        change.put("field", field);
        change.put("before", before == null ? "（空）" : before);
        change.put("after", after == null ? "（空）" : after);
        changes.add(change);
    }

    private String formatTime(LocalDateTime time) {
        return time == null ? null : time.format(TIME_FORMAT);
    }
}
