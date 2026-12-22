package com.example.elderhealthexam.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.example.elderhealthexam.dto.DoctorScheduleDTO;
import com.example.elderhealthexam.dto.DoctorScheduleQuery;
import com.example.elderhealthexam.entity.DoctorSchedule;
import com.example.elderhealthexam.vo.DoctorScheduleVO;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 医护人员排班服务。
 */
public interface DoctorScheduleService extends IService<DoctorSchedule> {

    /**
     * 分页查询排班（返回体包含医护人员姓名，便于前端直接展示）。
     */
    Page<DoctorScheduleVO> pageSchedule(DoctorScheduleQuery query);

    /**
     * 新增排班。
     */
    Long createSchedule(DoctorScheduleDTO dto);

    /**
     * 修改排班。
     */
    void updateSchedule(DoctorScheduleDTO dto);

    /**
     * 删除排班。已占用名额的班次不允许删除。
     */
    void deleteSchedule(Long id);

    /**
     * 查询某一天的排班（含医护人员信息）。
     *
     * @param date       排班日期
     * @param doctorId   医护人员 ID，可为 null 表示不过滤
     * @param onlyUsable 是否只返回仍可接单的班次
     */
    java.util.List<DoctorScheduleVO> listByDate(LocalDate date, Long doctorId, boolean onlyUsable);

    /**
     * 校验医护人员在指定时间是否有可接单的排班。
     *
     * <p>判定规则：排班日期与上门日期一致、上门时间落在班次时间区间内、
     * 班次状态为可预约、且已接单数小于最大接单数。</p>
     *
     * @param doctorId        医护人员 ID
     * @param appointmentTime 上门体检时间
     * @return 命中的排班；无可用排班返回 {@code null}
     */
    DoctorSchedule findAvailableSchedule(Long doctorId, LocalDateTime appointmentTime);

    /**
     * 占用 / 释放排班名额。
     *
     * @param scheduleId 排班 ID
     * @param delta      正数占用，负数释放
     */
    void updateBookedCount(Long scheduleId, int delta);
}
