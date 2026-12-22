package com.example.elderhealthexam.assistant.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.elderhealthexam.entity.DoctorSchedule;
import com.example.elderhealthexam.service.DoctorScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;

/**
 * 可预约时段查询服务（供 Agent 工具与确认接口复用）。
 */
@Service
@RequiredArgsConstructor
public class SlotAvailabilityService {

    private final DoctorScheduleService doctorScheduleService;

    /**
     * 查询指定日期范围内所有可用班次：status=1 且 booked_count < max_appointments。
     * <p>结果按日期、开始时间升序。</p>
     */
    public List<DoctorSchedule> listAvailableSchedules(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            return Collections.emptyList();
        }
        List<DoctorSchedule> list = doctorScheduleService.list(Wrappers.<DoctorSchedule>lambdaQuery()
                .eq(DoctorSchedule::getStatus, 1)
                .ge(DoctorSchedule::getScheduleDate, startDate)
                .le(DoctorSchedule::getScheduleDate, endDate)
                .apply("booked_count < max_appointments")
                .orderByAsc(DoctorSchedule::getScheduleDate)
                .orderByAsc(DoctorSchedule::getStartTime));
        return list == null ? Collections.emptyList() : list;
    }

    /**
     * 指定上门时间是否落在至少一个可用班次的时间区间内。
     */
    public boolean hasAvailableSlot(LocalDateTime appointmentTime) {
        if (appointmentTime == null) {
            return false;
        }
        LocalDate date = appointmentTime.toLocalDate();
        LocalTime time = appointmentTime.toLocalTime();
        return listAvailableSchedules(date, date).stream()
                .filter(s -> s.getStartTime() != null && s.getEndTime() != null)
                .anyMatch(s -> !time.isBefore(s.getStartTime()) && !time.isAfter(s.getEndTime()));
    }
}
