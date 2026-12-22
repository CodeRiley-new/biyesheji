package com.example.elderhealthexam.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.DoctorScheduleDTO;
import com.example.elderhealthexam.dto.DoctorScheduleQuery;
import com.example.elderhealthexam.entity.DoctorSchedule;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.mapper.DoctorScheduleMapper;
import com.example.elderhealthexam.mapper.UserMapper;
import com.example.elderhealthexam.service.DoctorScheduleService;
import com.example.elderhealthexam.utils.SecurityUtils;
import com.example.elderhealthexam.vo.DoctorScheduleVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 医护人员排班服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DoctorScheduleServiceImpl extends ServiceImpl<DoctorScheduleMapper, DoctorSchedule>
        implements DoctorScheduleService {

    private final UserMapper userMapper;

    @Override
    public Page<DoctorScheduleVO> pageSchedule(DoctorScheduleQuery query) {
        // 医护人员只能看自己的排班
        Long doctorIdFilter = query.getDoctorId();
        if (SecurityUtils.isDoctor()) {
            doctorIdFilter = SecurityUtils.getCurrentUserId();
        }

        LambdaQueryWrapper<DoctorSchedule> wrapper = Wrappers.<DoctorSchedule>lambdaQuery()
                .eq(doctorIdFilter != null, DoctorSchedule::getDoctorId, doctorIdFilter)
                .eq(query.getCommunityId() != null, DoctorSchedule::getCommunityId, query.getCommunityId())
                .eq(query.getStatus() != null, DoctorSchedule::getStatus, query.getStatus())
                .ge(query.getStartDate() != null, DoctorSchedule::getScheduleDate, query.getStartDate())
                .le(query.getEndDate() != null, DoctorSchedule::getScheduleDate, query.getEndDate())
                .orderByDesc(DoctorSchedule::getScheduleDate)
                .orderByAsc(DoctorSchedule::getStartTime);

        Page<DoctorSchedule> entityPage = page(new Page<>(query.getCurrent(), query.getSize()), wrapper);
        return toVoPage(entityPage);
    }

    /** 实体分页转 VO 分页，批量补齐医生姓名，避免 N+1 */
    private Page<DoctorScheduleVO> toVoPage(Page<DoctorSchedule> entityPage) {
        Page<DoctorScheduleVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        List<DoctorSchedule> records = entityPage.getRecords();
        if (records.isEmpty()) {
            voPage.setRecords(Collections.emptyList());
            return voPage;
        }

        List<Long> doctorIds = records.stream().map(DoctorSchedule::getDoctorId).distinct().toList();
        Map<Long, SysUser> doctorById = doctorIds.isEmpty()
                ? Collections.emptyMap()
                : userMapper.selectBatchIds(doctorIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, u -> u, (a, b) -> a));

        voPage.setRecords(records.stream().map(s -> toVo(s, doctorById.get(s.getDoctorId()))).toList());
        return voPage;
    }

    private DoctorScheduleVO toVo(DoctorSchedule s, SysUser doctor) {
        DoctorScheduleVO vo = new DoctorScheduleVO();
        BeanUtils.copyProperties(s, vo);
        if (doctor != null) {
            vo.setDoctorName(doctor.getRealName());
            vo.setDoctorPhone(doctor.getPhone());
        }
        int max = s.getMaxAppointments() == null ? 0 : s.getMaxAppointments();
        int booked = s.getBookedCount() == null ? 0 : s.getBookedCount();
        vo.setRemaining(Math.max(0, max - booked));
        vo.setStatusLabel(s.getStatus() != null && s.getStatus() == 1 ? "可预约" : "已满/停诊");
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSchedule(DoctorScheduleDTO dto) {
        validateTimeRange(dto.getStartTime(), dto.getEndTime());
        validateDoctor(dto.getDoctorId());
        validateOverlap(dto, null);

        DoctorSchedule entity = new DoctorSchedule();
        BeanUtils.copyProperties(dto, entity);
        entity.setId(null);
        entity.setDeleted(0);
        if (entity.getMaxAppointments() == null) {
            entity.setMaxAppointments(5);
        }
        entity.setBookedCount(0);
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }

        save(entity);
        log.info("新增排班, id={}, doctorId={}, date={}", entity.getId(), entity.getDoctorId(), entity.getScheduleDate());
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSchedule(DoctorScheduleDTO dto) {
        if (dto.getId() == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "修改时必须传入排班 ID");
        }
        DoctorSchedule existing = getById(dto.getId());
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "排班不存在");
        }
        validateTimeRange(dto.getStartTime(), dto.getEndTime());
        validateDoctor(dto.getDoctorId());
        validateOverlap(dto, dto.getId());

        // 最大接单数不能小于已接单数，否则名额会被算成负数
        if (dto.getMaxAppointments() != null) {
            int booked = existing.getBookedCount() == null ? 0 : existing.getBookedCount();
            if (dto.getMaxAppointments() < booked) {
                throw new BusinessException(ResultCode.PARAM_ERROR,
                        "最大接单数不能小于当前已接单数 " + booked);
            }
        }

        DoctorSchedule update = new DoctorSchedule();
        BeanUtils.copyProperties(dto, update);
        update.setId(dto.getId());
        // 已接单数与归属不允许通过接口直接改动
        update.setBookedCount(null);
        updateById(update);
        log.info("修改排班, id={}", dto.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSchedule(Long id) {
        DoctorSchedule existing = getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "排班不存在");
        }
        int booked = existing.getBookedCount() == null ? 0 : existing.getBookedCount();
        if (booked > 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "该班次已被占用 " + booked + " 个名额，无法删除。请先将相关预约改派或取消。");
        }
        removeById(id);
        log.info("删除排班, id={}", id);
    }

    @Override
    public List<DoctorScheduleVO> listByDate(LocalDate date, Long doctorId, boolean onlyUsable) {
        if (date == null) {
            date = LocalDate.now();
        }
        LambdaQueryWrapper<DoctorSchedule> wrapper = Wrappers.<DoctorSchedule>lambdaQuery()
                .eq(DoctorSchedule::getScheduleDate, date)
                .eq(doctorId != null, DoctorSchedule::getDoctorId, doctorId)
                .eq(onlyUsable, DoctorSchedule::getStatus, 1)
                .orderByAsc(DoctorSchedule::getStartTime);

        List<DoctorSchedule> list = list(wrapper);
        if (onlyUsable) {
            list = list.stream().filter(this::hasCapacity).toList();
        }
        if (list.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> doctorIds = list.stream().map(DoctorSchedule::getDoctorId).distinct().toList();
        Map<Long, SysUser> doctorById = userMapper.selectBatchIds(doctorIds).stream()
                .collect(Collectors.toMap(SysUser::getId, u -> u, (a, b) -> a));
        return list.stream().map(s -> toVo(s, doctorById.get(s.getDoctorId()))).toList();
    }

    /** 是否仍有剩余名额且处于可预约状态 */
    private boolean hasCapacity(DoctorSchedule s) {
        int max = s.getMaxAppointments() == null ? 0 : s.getMaxAppointments();
        int booked = s.getBookedCount() == null ? 0 : s.getBookedCount();
        return s.getStatus() != null && s.getStatus() == 1 && booked < max;
    }

    @Override
    public DoctorSchedule findAvailableSchedule(Long doctorId, LocalDateTime appointmentTime) {
        if (doctorId == null || appointmentTime == null) {
            return null;
        }
        LocalDate date = appointmentTime.toLocalDate();
        LocalTime time = appointmentTime.toLocalTime();

        List<DoctorSchedule> candidates = list(Wrappers.<DoctorSchedule>lambdaQuery()
                .eq(DoctorSchedule::getDoctorId, doctorId)
                .eq(DoctorSchedule::getScheduleDate, date)
                .eq(DoctorSchedule::getStatus, 1));

        return candidates.stream()
                .filter(s -> s.getStartTime() != null && s.getEndTime() != null)
                // 上门时间必须落在班次区间内
                .filter(s -> !time.isBefore(s.getStartTime()) && !time.isAfter(s.getEndTime()))
                .filter(this::hasCapacity)
                .findFirst()
                .orElse(null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateBookedCount(Long scheduleId, int delta) {
        if (scheduleId == null || delta == 0) {
            return;
        }
        if (delta > 0) {
            // 占用名额：用带条件的 UPDATE 保证并发下不会超出上限
            // SQL：UPDATE doctor_schedule SET booked_count = booked_count + delta
            //      WHERE id = ? AND status = 1 AND booked_count + delta <= max_appointments
            LambdaUpdateWrapper<DoctorSchedule> wrapper = Wrappers.<DoctorSchedule>lambdaUpdate()
                    .eq(DoctorSchedule::getId, scheduleId)
                    .eq(DoctorSchedule::getStatus, 1)
                    .apply("booked_count + {0} <= max_appointments", delta)
                    .setSql("booked_count = booked_count + " + delta);
            boolean ok = update(wrapper);
            if (!ok) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR,
                        "该班次名额已满或已停诊，派单失败");
            }
            log.info("占用排班名额, scheduleId={}, delta={}", scheduleId, delta);
        } else {
            // 释放名额：保证不会减成负数
            LambdaUpdateWrapper<DoctorSchedule> wrapper = Wrappers.<DoctorSchedule>lambdaUpdate()
                    .eq(DoctorSchedule::getId, scheduleId)
                    .apply("booked_count + ({0}) >= 0", delta)
                    .setSql("booked_count = booked_count + (" + delta + ")");
            update(wrapper);
            log.info("释放排班名额, scheduleId={}, delta={}", scheduleId, delta);
        }
    }

    /** 班次时间区间合法性 */
    private void validateTimeRange(LocalTime start, LocalTime end) {
        if (start != null && end != null && !end.isAfter(start)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "班次结束时间必须晚于开始时间");
        }
    }

    /** 被排班的人必须存在且角色为医护人员 */
    private void validateDoctor(Long doctorId) {
        if (doctorId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "医护人员不能为空");
        }
        SysUser doctor = userMapper.selectById(doctorId);
        if (doctor == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "医护人员不存在");
        }
        if (!SecurityUtils.ROLE_DOCTOR.equals(doctor.getRole())) {
            throw new BusinessException(ResultCode.PARAM_ERROR,
                    "用户「" + doctor.getRealName() + "」不是医护人员，无法排班");
        }
    }

    /** 同一医生同一天不允许班次时间重叠 */
    private void validateOverlap(DoctorScheduleDTO dto, Long excludeId) {
        if (dto.getDoctorId() == null || dto.getScheduleDate() == null
                || dto.getStartTime() == null || dto.getEndTime() == null) {
            return;
        }
        List<DoctorSchedule> sameDay = list(Wrappers.<DoctorSchedule>lambdaQuery()
                .eq(DoctorSchedule::getDoctorId, dto.getDoctorId())
                .eq(DoctorSchedule::getScheduleDate, dto.getScheduleDate())
                .ne(excludeId != null, DoctorSchedule::getId, excludeId));

        for (DoctorSchedule s : sameDay) {
            if (s.getStartTime() == null || s.getEndTime() == null) {
                continue;
            }
            // 区间重叠判定：新开始 < 旧结束 && 新结束 > 旧开始
            boolean overlap = dto.getStartTime().isBefore(s.getEndTime())
                    && dto.getEndTime().isAfter(s.getStartTime());
            if (overlap) {
                throw new BusinessException(ResultCode.DATA_DUPLICATE,
                        "该医生在 " + s.getStartTime() + " - " + s.getEndTime() + " 已有排班，时间不能重叠");
            }
        }
    }
}
