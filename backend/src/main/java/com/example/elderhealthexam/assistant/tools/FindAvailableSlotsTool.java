package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.assistant.service.SlotAvailabilityService;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.entity.DoctorSchedule;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 工具：查询未来可预约的上门时段（所有医生可用排班与剩余名额）。
 * <p>仅限 Agent 内部调用，不额外暴露公网 REST 接口。</p>
 */
@Component
@RequiredArgsConstructor
public class FindAvailableSlotsTool implements Tool {

    private static final int MAX_SLOTS = 30;
    private static final int MAX_RANGE_DAYS = 7;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final SlotAvailabilityService slotAvailabilityService;
    private final UserMapper userMapper;

    @Override
    public String name() {
        return "findAvailableSlots";
    }

    @Override
    public String description() {
        return "查询指定日期范围内可预约的上门时段，最多返回 30 条，按日期和开始时间排序。不传日期默认查询今天到未来 7 天。";
    }

    @Override
    public String label() {
        return "正在查询可预约时段";
    }

    @Override
    public String endLabel() {
        return "已查询可预约时段";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("ELDER");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();

        Map<String, Object> startDate = new LinkedHashMap<>();
        startDate.put("type", "string");
        startDate.put("description", "开始日期，格式 yyyy-MM-dd，不传默认今天");
        properties.put("startDate", startDate);

        Map<String, Object> endDate = new LinkedHashMap<>();
        endDate.put("type", "string");
        endDate.put("description", "结束日期，格式 yyyy-MM-dd，范围最大 7 天");
        properties.put("endDate", endDate);

        Map<String, Object> timeOfDay = new LinkedHashMap<>();
        timeOfDay.put("type", "string");
        timeOfDay.put("enum", List.of("MORNING", "AFTERNOON", "ANY"));
        timeOfDay.put("description", "时段：MORNING 上午、AFTERNOON 下午、ANY 不限");
        properties.put("timeOfDay", timeOfDay);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of());
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        LocalDate today = LocalDate.now(ZONE);
        LocalDate start = parseDate(ToolArgs.getString(args, "startDate"), "startDate");
        LocalDate end = parseDate(ToolArgs.getString(args, "endDate"), "endDate");
        if (start == null) {
            start = today;
        }
        if (end == null) {
            end = start.plusDays(MAX_RANGE_DAYS);
        }
        if (start.isBefore(today)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "只能查询今天及以后的时段");
        }
        if (end.isBefore(start)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "结束日期不能早于开始日期");
        }
        if (end.isAfter(start.plusDays(MAX_RANGE_DAYS))) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "查询日期范围不能超过 7 天");
        }

        String timeOfDay = ToolArgs.getString(args, "timeOfDay");
        String period = StringUtils.hasText(timeOfDay) ? timeOfDay.toUpperCase(Locale.ROOT) : "ANY";
        if (!List.of("MORNING", "AFTERNOON", "ANY").contains(period)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "时段只能是 MORNING、AFTERNOON 或 ANY");
        }

        List<DoctorSchedule> schedules = slotAvailabilityService.listAvailableSchedules(start, end);
        List<DoctorSchedule> filtered = schedules.stream()
                .filter(s -> s.getStartTime() != null && s.getEndTime() != null)
                .filter(s -> {
                    if ("MORNING".equals(period)) {
                        return s.getStartTime().isBefore(LocalTime.NOON);
                    }
                    if ("AFTERNOON".equals(period)) {
                        return !s.getStartTime().isBefore(LocalTime.NOON);
                    }
                    return true;
                })
                .limit(MAX_SLOTS)
                .toList();

        Map<Long, String> doctorNames = loadDoctorNames(filtered);
        List<Map<String, Object>> slots = new ArrayList<>();
        for (DoctorSchedule s : filtered) {
            Map<String, Object> slot = new LinkedHashMap<>();
            slot.put("date", s.getScheduleDate() == null ? null : s.getScheduleDate().format(DATE_FORMAT));
            slot.put("startTime", s.getStartTime().format(TIME_FORMAT));
            slot.put("endTime", s.getEndTime().format(TIME_FORMAT));
            slot.put("doctorId", s.getDoctorId());
            slot.put("doctorName", doctorNames.get(s.getDoctorId()));
            int max = s.getMaxAppointments() == null ? 0 : s.getMaxAppointments();
            int booked = s.getBookedCount() == null ? 0 : s.getBookedCount();
            slot.put("remaining", Math.max(0, max - booked));
            slots.add(slot);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("slots", slots);
        return result;
    }

    private Map<Long, String> loadDoctorNames(List<DoctorSchedule> schedules) {
        List<Long> doctorIds = schedules.stream()
                .map(DoctorSchedule::getDoctorId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (doctorIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<SysUser> users = userMapper.selectBatchIds(doctorIds);
        if (users == null) {
            return Collections.emptyMap();
        }
        return users.stream().collect(Collectors.toMap(SysUser::getId,
                u -> u.getRealName() == null ? u.getUsername() : u.getRealName(), (a, b) -> a));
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
