package com.example.elderhealthexam.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.elderhealthexam.dto.AppointmentQuery;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.Elderly;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.mapper.AppointmentMapper;
import com.example.elderhealthexam.mapper.ElderlyMapper;
import com.example.elderhealthexam.mapper.ExamPackageMapper;
import com.example.elderhealthexam.mapper.UserMapper;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.DashboardService;
import com.example.elderhealthexam.utils.SecurityUtils;
import com.example.elderhealthexam.vo.AppointmentVO;
import com.example.elderhealthexam.vo.DashboardVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统计看板服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private final AppointmentMapper appointmentMapper;
    private final ElderlyMapper elderlyMapper;
    private final ExamPackageMapper examPackageMapper;
    private final UserMapper userMapper;
    private final AppointmentService appointmentService;

    @Override
    public DashboardVO getDashboard() {
        DashboardVO vo = new DashboardVO();

        boolean admin = SecurityUtils.isAdmin();
        boolean doctor = SecurityUtils.isDoctor();
        Long currentUserId = SecurityUtils.getCurrentUserId();

        // ==================== 基础总量 ====================
        if (admin) {
            vo.setElderlyTotal(elderlyMapper.selectCount(null));
            vo.setDoctorTotal(userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                    .eq(SysUser::getRole, SecurityUtils.ROLE_DOCTOR)));
        } else if (doctor) {
            // 医生视角：能服务的老人数按已有预约去重统计
            vo.setElderlyTotal(null);
            vo.setDoctorTotal(null);
        } else {
            // 老人/家属视角：名下档案数
            vo.setElderlyTotal(elderlyMapper.selectCount(Wrappers.<Elderly>lambdaQuery()
                    .eq(Elderly::getUserId, currentUserId)));
            vo.setDoctorTotal(null);
        }
        vo.setPackageTotal(examPackageMapper.selectCount(Wrappers.<ExamPackage>lambdaQuery()
                .eq(ExamPackage::getStatus, 1)));

        // ==================== 预约统计（复用服务层的数据权限） ====================
        AppointmentQuery all = new AppointmentQuery();
        all.setCurrent(1L);
        all.setSize(1L);
        vo.setAppointmentTotal(appointmentService.pageAppointment(all).getTotal());

        vo.setPendingDispatchCount(countByStatus(Appointment.Status.PENDING_DISPATCH.getCode()));

        long processing = countByStatus(Appointment.Status.DISPATCHED.getCode())
                + countByStatus(Appointment.Status.ACCEPTED.getCode())
                + countByStatus(Appointment.Status.EXAMINING.getCode());
        vo.setProcessingCount(processing);
        vo.setCancelledCount(countByStatus(Appointment.Status.CANCELLED.getCode()));

        // 本月已完成
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        vo.setMonthFinishedCount(countWithScope(Wrappers.<Appointment>lambdaQuery()
                .eq(Appointment::getStatus, Appointment.Status.FINISHED.getCode())
                .ge(Appointment::getFinishTime, monthStart)));

        // ==================== 状态分布 ====================
        Map<Integer, Long> distribution = new LinkedHashMap<>();
        for (Appointment.Status s : Appointment.Status.values()) {
            distribution.put(s.getCode(), countByStatus(s.getCode()));
        }
        vo.setStatusDistribution(distribution);

        // ==================== 近 7 天预约量 ====================
        Map<String, Long> daily = new LinkedHashMap<>();
        LocalDate today = LocalDate.now();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            long count = countWithScope(Wrappers.<Appointment>lambdaQuery()
                    .ge(Appointment::getAppointmentTime, day.atStartOfDay())
                    .le(Appointment::getAppointmentTime, day.atTime(23, 59, 59)));
            daily.put(day.toString(), count);
        }
        vo.setRecentDailyCount(daily);

        // ==================== 最近预约 ====================
        AppointmentQuery recent = new AppointmentQuery();
        recent.setCurrent(1L);
        recent.setSize(5L);
        List<AppointmentVO> recentList = appointmentService.pageAppointment(recent).getRecords();
        vo.setRecentAppointments(recentList);

        return vo;
    }

    /** 按状态统计（自动带上角色数据范围） */
    private long countByStatus(Integer status) {
        return countWithScope(Wrappers.<Appointment>lambdaQuery()
                .eq(Appointment::getStatus, status));
    }

    /**
     * 带数据范围的数量统计。
     * <p>与 {@code AppointmentService#pageAppointment} 保持一致的可见性规则。</p>
     */
    private long countWithScope(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Appointment> wrapper) {
        if (SecurityUtils.isDoctor()) {
            wrapper.eq(Appointment::getDoctorId, SecurityUtils.getCurrentUserId());
        } else if (SecurityUtils.isElder()) {
            Long uid = SecurityUtils.getCurrentUserId();
            List<Long> myElderlyIds = elderlyMapper.selectList(Wrappers.<Elderly>lambdaQuery()
                            .select(Elderly::getId)
                            .eq(Elderly::getUserId, uid))
                    .stream().map(Elderly::getId).toList();
            wrapper.and(w -> {
                w.eq(Appointment::getFamilyId, uid);
                if (!myElderlyIds.isEmpty()) {
                    w.or().in(Appointment::getElderlyId, myElderlyIds);
                }
            });
        }
        Long c = appointmentMapper.selectCount(wrapper);
        return c == null ? 0L : c;
    }
}
