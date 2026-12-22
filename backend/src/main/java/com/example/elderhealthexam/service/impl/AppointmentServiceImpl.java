package com.example.elderhealthexam.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.AppointmentDTO;
import com.example.elderhealthexam.dto.AppointmentQuery;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.DoctorSchedule;
import com.example.elderhealthexam.entity.Elderly;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.entity.HealthRecord;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.mapper.AppointmentMapper;
import com.example.elderhealthexam.mapper.ElderlyMapper;
import com.example.elderhealthexam.mapper.ExamPackageMapper;
import com.example.elderhealthexam.mapper.HealthRecordMapper;
import com.example.elderhealthexam.mapper.UserMapper;
import com.example.elderhealthexam.service.AppointmentLogService;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.DoctorScheduleService;
import com.example.elderhealthexam.utils.SecurityUtils;
import com.example.elderhealthexam.vo.AppointmentVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 预约单服务实现。
 *
 * <p>集中管理预约状态机，所有状态变更都必须经过 {@link #assertTransition} 校验，
 * 避免出现非法跳转（例如从「待派单」直接到「已完成」）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppointmentServiceImpl extends ServiceImpl<AppointmentMapper, Appointment>
        implements AppointmentService {

    private final ElderlyMapper elderlyMapper;
    private final UserMapper userMapper;
    private final ExamPackageMapper examPackageMapper;
    private final HealthRecordMapper healthRecordMapper;
    private final DoctorScheduleService doctorScheduleService;
    /** 状态日志：每次状态流转都会留痕，供审计与轨迹查询 */
    private final AppointmentLogService appointmentLogService;

    /** 允许的状态流转：key 为当前状态，value 为可流转到的状态集合 */
    private static final Map<Integer, Set<Integer>> ALLOWED_TRANSITIONS = Map.of(
            Appointment.Status.PENDING_DISPATCH.getCode(), Set.of(
                    Appointment.Status.DISPATCHED.getCode(),
                    Appointment.Status.CANCELLED.getCode()),
            Appointment.Status.DISPATCHED.getCode(), Set.of(
                    Appointment.Status.ACCEPTED.getCode(),
                    Appointment.Status.DISPATCHED.getCode(),   // 允许改派
                    Appointment.Status.CANCELLED.getCode()),
            Appointment.Status.ACCEPTED.getCode(), Set.of(
                    Appointment.Status.EXAMINING.getCode(),
                    Appointment.Status.CANCELLED.getCode()),
            Appointment.Status.EXAMINING.getCode(), Set.of(
                    Appointment.Status.FINISHED.getCode(),
                    Appointment.Status.CANCELLED.getCode()),
            // 已完成 / 已取消为终态，不允许再流转
            Appointment.Status.FINISHED.getCode(), Collections.emptySet(),
            Appointment.Status.CANCELLED.getCode(), Collections.emptySet());

    /** 状态文本 */
    private static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        for (Appointment.Status s : Appointment.Status.values()) {
            if (s.getCode().equals(status)) {
                return s.getDesc();
            }
        }
        return "未知";
    }

    // ==================== 查询 ====================

    @Override
    public Page<AppointmentVO> pageAppointment(AppointmentQuery query) {
        LambdaQueryWrapper<Appointment> wrapper = buildQueryWrapper(query);
        Page<Appointment> entityPage = page(new Page<>(query.getCurrent(), query.getSize()), wrapper);
        return toVoPage(entityPage);
    }

    /**
     * 组装查询条件，并按当前登录角色限定数据范围：
     * <ul>
     *   <li>管理员：可查看全部</li>
     *   <li>医护人员：只看派给自己的</li>
     *   <li>老人/家属：只看自己名下老人的</li>
     * </ul>
     */
    private LambdaQueryWrapper<Appointment> buildQueryWrapper(AppointmentQuery query) {
        LambdaQueryWrapper<Appointment> wrapper = Wrappers.<Appointment>lambdaQuery()
                .eq(query.getStatus() != null, Appointment::getStatus, query.getStatus())
                .eq(query.getElderlyId() != null, Appointment::getElderlyId, query.getElderlyId())
                .eq(query.getDoctorId() != null, Appointment::getDoctorId, query.getDoctorId())
                .eq(query.getPackageId() != null, Appointment::getPackageId, query.getPackageId())
                .eq(query.getFamilyId() != null, Appointment::getFamilyId, query.getFamilyId())
                .ge(query.getStartDate() != null, Appointment::getAppointmentTime,
                        query.getStartDate() == null ? null : query.getStartDate().atStartOfDay())
                .le(query.getEndDate() != null, Appointment::getAppointmentTime,
                        query.getEndDate() == null ? null : query.getEndDate().atTime(23, 59, 59))
                .orderByDesc(Appointment::getId);

        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(Appointment::getAppointmentNo, kw)
                    .or().like(Appointment::getContactName, kw)
                    .or().like(Appointment::getContactPhone, kw)
                    .or().like(Appointment::getAddress, kw));
        }

        // 数据权限
        if (SecurityUtils.isDoctor()) {
            wrapper.eq(Appointment::getDoctorId, SecurityUtils.getCurrentUserId());
        } else if (SecurityUtils.isElder()) {
            List<Long> myElderlyIds = elderlyIdsOfCurrentUser();
            // 没有任何档案时直接返回空集，避免查出他人数据
            wrapper.and(w -> {
                w.eq(Appointment::getFamilyId, SecurityUtils.getCurrentUserId());
                if (!myElderlyIds.isEmpty()) {
                    w.or().in(Appointment::getElderlyId, myElderlyIds);
                }
            });
        }
        return wrapper;
    }

    /** 当前登录用户名下的老人档案 ID */
    private List<Long> elderlyIdsOfCurrentUser() {
        Long userId = SecurityUtils.getCurrentUserId();
        if (userId == null) {
            return Collections.emptyList();
        }
        return elderlyMapper.selectList(Wrappers.<Elderly>lambdaQuery()
                        .select(Elderly::getId)
                        .eq(Elderly::getUserId, userId))
                .stream().map(Elderly::getId).toList();
    }

    /** 批量转换 VO，一次性把老人/套餐/医生信息补齐 */
    private Page<AppointmentVO> toVoPage(Page<Appointment> entityPage) {
        Page<AppointmentVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        List<Appointment> records = entityPage.getRecords();
        if (records.isEmpty()) {
            voPage.setRecords(Collections.emptyList());
            return voPage;
        }

        List<Long> elderlyIds = records.stream().map(Appointment::getElderlyId).filter(Objects::nonNull).distinct().toList();
        List<Long> packageIds = records.stream().map(Appointment::getPackageId).filter(Objects::nonNull).distinct().toList();
        List<Long> userIds = new ArrayList<>();
        records.forEach(a -> {
            if (a.getDoctorId() != null) {
                userIds.add(a.getDoctorId());
            }
            if (a.getFamilyId() != null) {
                userIds.add(a.getFamilyId());
            }
        });
        List<Long> appointmentIds = records.stream().map(Appointment::getId).toList();

        Map<Long, Elderly> elderlyById = elderlyIds.isEmpty() ? Collections.emptyMap()
                : elderlyMapper.selectBatchIds(elderlyIds).stream()
                        .collect(Collectors.toMap(Elderly::getId, e -> e, (a, b) -> a));
        Map<Long, ExamPackage> packageById = packageIds.isEmpty() ? Collections.emptyMap()
                : examPackageMapper.selectBatchIds(packageIds).stream()
                        .collect(Collectors.toMap(ExamPackage::getId, p -> p, (a, b) -> a));
        Map<Long, SysUser> userById = userIds.isEmpty() ? Collections.emptyMap()
                : userMapper.selectBatchIds(userIds.stream().distinct().toList()).stream()
                        .collect(Collectors.toMap(SysUser::getId, u -> u, (a, b) -> a));

        // 哪些预约已有报告
        Set<Long> hasReportIds = appointmentIds.isEmpty() ? Collections.emptySet()
                : healthRecordMapper.selectList(Wrappers.<HealthRecord>lambdaQuery()
                        .select(HealthRecord::getAppointmentId)
                        .in(HealthRecord::getAppointmentId, appointmentIds))
                .stream().map(HealthRecord::getAppointmentId).collect(Collectors.toSet());

        voPage.setRecords(records.stream().map(a -> {
            AppointmentVO vo = new AppointmentVO();
            BeanUtils.copyProperties(a, vo);
            vo.setStatusLabel(statusLabel(a.getStatus()));
            vo.setHasReport(hasReportIds.contains(a.getId()));

            Elderly e = a.getElderlyId() == null ? null : elderlyById.get(a.getElderlyId());
            if (e != null) {
                vo.setElderlyName(e.getName());
                vo.setElderlyGender(e.getGender());
                vo.setElderlyPhone(e.getPhone());
            }
            ExamPackage p = a.getPackageId() == null ? null : packageById.get(a.getPackageId());
            if (p != null) {
                vo.setPackageName(p.getPackageName());
            }
            SysUser doctor = a.getDoctorId() == null ? null : userById.get(a.getDoctorId());
            if (doctor != null) {
                vo.setDoctorName(doctor.getRealName());
                vo.setDoctorPhone(doctor.getPhone());
            }
            SysUser family = a.getFamilyId() == null ? null : userById.get(a.getFamilyId());
            if (family != null) {
                vo.setFamilyName(family.getRealName());
            }
            return vo;
        }).toList());
        return voPage;
    }

    @Override
    public AppointmentVO getDetail(Long id) {
        Appointment appointment = getById(id);
        if (appointment == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "预约单不存在");
        }
        assertCanView(appointment);

        Page<Appointment> single = new Page<>(1, 1, 1);
        single.setRecords(List.of(appointment));
        return toVoPage(single).getRecords().get(0);
    }

    /** 查看权限：管理员不限；医生仅本人；老人/家属仅本人相关 */
    private void assertCanView(Appointment appointment) {
        if (SecurityUtils.isAdmin()) {
            return;
        }
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (SecurityUtils.isDoctor()) {
            if (!Objects.equals(appointment.getDoctorId(), currentUserId)) {
                throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该预约单");
            }
            return;
        }
        boolean mine = Objects.equals(appointment.getFamilyId(), currentUserId);
        if (!mine && appointment.getElderlyId() != null) {
            Elderly e = elderlyMapper.selectById(appointment.getElderlyId());
            mine = e != null && Objects.equals(e.getUserId(), currentUserId);
        }
        if (!mine) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该预约单");
        }
    }

    // ==================== 状态流转 ====================

    /**
     * 校验状态流转是否合法。
     *
     * @param current 当前状态
     * @param target  目标状态
     * @param action  操作名称，用于异常提示
     */
    private void assertTransition(Integer current, Integer target, String action) {
        Set<Integer> allowed = ALLOWED_TRANSITIONS.getOrDefault(current, Collections.emptySet());
        if (!allowed.contains(target)) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "当前状态为「" + statusLabel(current) + "」，不允许执行「" + action + "」操作");
        }
    }

    /** 只有指定角色可执行该操作 */
    private void assertDoctorSelf(Appointment appointment, String action) {
        if (SecurityUtils.isAdmin()) {
            return;
        }
        if (!SecurityUtils.isDoctor()) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有医护人员可以" + action);
        }
        if (!Objects.equals(appointment.getDoctorId(), SecurityUtils.getCurrentUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "该预约单未派给您，无法" + action);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAppointment(AppointmentDTO dto) {
        // 1. 解析并校验老人档案（含数据权限）
        Elderly elderly = elderlyMapper.selectById(dto.getElderlyId());
        if (dto.getElderlyId() == null) {
            // 老人/家属未指定时自动取本人档案
            List<Long> mine = elderlyIdsOfCurrentUser();
            if (mine.isEmpty()) {
                throw new BusinessException(ResultCode.DATA_NOT_EXIST, "您还没有老人档案，请先完善档案后再预约");
            }
            elderly = elderlyMapper.selectById(mine.get(0));
        } else {
            if (elderly == null) {
                throw new BusinessException(ResultCode.DATA_NOT_EXIST, "老人档案不存在");
            }
            if (!SecurityUtils.isAdmin() && !Objects.equals(elderly.getUserId(), SecurityUtils.getCurrentUserId())) {
                throw new BusinessException(ResultCode.FORBIDDEN, "只能为本人或本人名下的老人预约");
            }
        }

        // 2. 校验套餐
        ExamPackage pkg = examPackageMapper.selectById(dto.getPackageId());
        if (pkg == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检套餐不存在");
        }
        if (pkg.getStatus() == null || pkg.getStatus() != 1) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该体检套餐已停用，无法预约");
        }

        // 3. 上门时间必须晚于当前时间
        if (dto.getAppointmentTime() == null || dto.getAppointmentTime().isBefore(LocalDateTime.now())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "上门体检时间必须晚于当前时间");
        }

        // 4. 同一老人不允许存在时间冲突的未完成预约
        Long conflict = count(Wrappers.<Appointment>lambdaQuery()
                .eq(Appointment::getElderlyId, elderly.getId())
                .eq(Appointment::getAppointmentTime, dto.getAppointmentTime())
                .notIn(Appointment::getStatus,
                        Appointment.Status.FINISHED.getCode(), Appointment.Status.CANCELLED.getCode()));
        if (conflict != null && conflict > 0) {
            throw new BusinessException(ResultCode.DATA_DUPLICATE, "该老人在同一时间已有一笔未完成的预约");
        }

        // 5. 落库
        Appointment appointment = new Appointment();
        BeanUtils.copyProperties(dto, appointment);
        appointment.setId(null);
        appointment.setElderlyId(elderly.getId());
        appointment.setFamilyId(SecurityUtils.getCurrentUserId());
        appointment.setStatus(Appointment.Status.PENDING_DISPATCH.getCode());
        appointment.setAppointmentNo(generateAppointmentNo());
        appointment.setDoctorId(null);
        appointment.setDeleted(0);

        // 联系方式未填时用档案里的兜底
        if (!StringUtils.hasText(appointment.getContactName())) {
            appointment.setContactName(elderly.getName());
        }
        if (!StringUtils.hasText(appointment.getContactPhone())) {
            appointment.setContactPhone(elderly.getPhone());
        }
        if (!StringUtils.hasText(appointment.getAddress())) {
            appointment.setAddress(elderly.getAddress());
        }

        save(appointment);
        // 记录「提交」日志（0 -> 0，表示建单动作本身）
        appointmentLogService.record(appointment.getId(), appointment.getAppointmentNo(),
                Appointment.Status.PENDING_DISPATCH.getCode(),
                Appointment.Status.PENDING_DISPATCH.getCode(),
                "提交", "老人/家属提交预约");
        log.info("创建预约, id={}, no={}, elderlyId={}", appointment.getId(), appointment.getAppointmentNo(), elderly.getId());
        return appointment.getId();
    }

    /** 生成预约单号：APT + yyyyMMdd + 6 位序列 */
    private String generateAppointmentNo() {
        String datePart = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String prefix = "APT" + datePart;
        // 取当天已有单据数 + 1，并做冲突兜底（并发下重试）
        for (int i = 0; i < 20; i++) {
            Long todayCount = count(Wrappers.<Appointment>lambdaQuery()
                    .likeRight(Appointment::getAppointmentNo, prefix));
            long seq = (todayCount == null ? 0 : todayCount) + 1 + i;
            String no = prefix + String.format("%06d", seq);
            Long exists = count(Wrappers.<Appointment>lambdaQuery().eq(Appointment::getAppointmentNo, no));
            if (exists == null || exists == 0) {
                return no;
            }
        }
        // 极端情况下退回时间戳，保证唯一
        return prefix + System.currentTimeMillis() % 1000000;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAppointment(AppointmentDTO dto) {
        if (dto.getId() == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "修改时必须传入预约单 ID");
        }
        Appointment existing = getById(dto.getId());
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "预约单不存在");
        }
        // 仅待派单状态允许修改内容
        if (!Appointment.Status.PENDING_DISPATCH.getCode().equals(existing.getStatus())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "当前状态为「" + statusLabel(existing.getStatus()) + "」，只有待派单的预约可以修改");
        }
        if (!SecurityUtils.isAdmin()
                && !Objects.equals(existing.getFamilyId(), SecurityUtils.getCurrentUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只能修改自己提交的预约");
        }
        if (dto.getAppointmentTime() != null && dto.getAppointmentTime().isBefore(LocalDateTime.now())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "上门体检时间必须晚于当前时间");
        }
        if (dto.getPackageId() != null) {
            ExamPackage pkg = examPackageMapper.selectById(dto.getPackageId());
            if (pkg == null) {
                throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检套餐不存在");
            }
            if (pkg.getStatus() == null || pkg.getStatus() != 1) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR, "该体检套餐已停用");
            }
        }

        Appointment update = new Appointment();
        BeanUtils.copyProperties(dto, update);
        update.setId(dto.getId());
        // 不允许通过修改接口改动状态、医生、单号
        update.setStatus(null);
        update.setDoctorId(null);
        update.setAppointmentNo(null);
        update.setElderlyId(null);
        updateById(update);
        log.info("修改预约, id={}", dto.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelAppointment(Long id, String cancelReason) {
        Appointment appointment = getById(id);
        if (appointment == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "预约单不存在");
        }
        assertTransition(appointment.getStatus(), Appointment.Status.CANCELLED.getCode(), "取消");

        // 权限：管理员可取消任意；老人/家属只能取消自己提交的；医生不能取消
        if (!SecurityUtils.isAdmin()) {
            if (SecurityUtils.isDoctor()) {
                throw new BusinessException(ResultCode.FORBIDDEN, "医护人员无权取消预约，请联系社区管理员");
            }
            boolean mine = Objects.equals(appointment.getFamilyId(), SecurityUtils.getCurrentUserId());
            if (!mine && appointment.getElderlyId() != null) {
                Elderly e = elderlyMapper.selectById(appointment.getElderlyId());
                mine = e != null && Objects.equals(e.getUserId(), SecurityUtils.getCurrentUserId());
            }
            if (!mine) {
                throw new BusinessException(ResultCode.FORBIDDEN, "只能取消自己提交的预约");
            }
            // 老人/家属仅在派单前可自行取消
            if (!Appointment.Status.PENDING_DISPATCH.getCode().equals(appointment.getStatus())) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR,
                        "医护人员已接单或已进入体检流程，请联系社区管理员取消");
            }
        }

        // 已占用排班名额的，取消时释放名额
        releaseScheduleIfBooked(appointment);

        Appointment update = new Appointment();
        update.setId(id);
        update.setStatus(Appointment.Status.CANCELLED.getCode());
        update.setCancelReason(StringUtils.hasText(cancelReason) ? cancelReason : "用户取消");
        updateById(update);
        appointmentLogService.record(id, appointment.getAppointmentNo(),
                appointment.getStatus(), Appointment.Status.CANCELLED.getCode(),
                "取消", StringUtils.hasText(cancelReason) ? cancelReason : "用户取消");
        log.info("取消预约, id={}, reason={}", id, cancelReason);
    }

    /**
     * 若该预约已占用排班名额，则释放。
     * <p>通过「是否已派单」判断，无需在预约表额外存排班 ID。</p>
     */
    private void releaseScheduleIfBooked(Appointment appointment) {
        if (appointment.getDoctorId() == null || appointment.getAppointmentTime() == null) {
            return;
        }
        // 已派单及之后的非终态才占用了名额
        Integer st = appointment.getStatus();
        boolean booked = Appointment.Status.DISPATCHED.getCode().equals(st)
                || Appointment.Status.ACCEPTED.getCode().equals(st)
                || Appointment.Status.EXAMINING.getCode().equals(st);
        if (!booked) {
            return;
        }
        DoctorSchedule schedule = doctorScheduleService.findAvailableSchedule(
                appointment.getDoctorId(), appointment.getAppointmentTime());
        if (schedule == null) {
            // 名额已满时 findAvailableSchedule 查不到，这里改为按日期+时间段匹配已占用的班次
            schedule = findScheduleIgnoringCapacity(appointment);
        }
        if (schedule != null) {
            doctorScheduleService.updateBookedCount(schedule.getId(), -1);
        }
    }

    /** 忽略名额上限，按日期与时间段匹配班次（用于释放名额场景） */
    private DoctorSchedule findScheduleIgnoringCapacity(Appointment appointment) {
        LocalDate date = appointment.getAppointmentTime().toLocalDate();
        LocalDateTime time = appointment.getAppointmentTime();
        List<DoctorSchedule> candidates = doctorScheduleService.list(Wrappers.<DoctorSchedule>lambdaQuery()
                .eq(DoctorSchedule::getDoctorId, appointment.getDoctorId())
                .eq(DoctorSchedule::getScheduleDate, date));
        return candidates.stream()
                .filter(s -> s.getStartTime() != null && s.getEndTime() != null)
                .filter(s -> !time.toLocalTime().isBefore(s.getStartTime())
                        && !time.toLocalTime().isAfter(s.getEndTime()))
                .findFirst()
                .orElse(null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void dispatch(Long id, Long doctorId) {
        Appointment appointment = getById(id);
        if (appointment == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "预约单不存在");
        }
        assertTransition(appointment.getStatus(), Appointment.Status.DISPATCHED.getCode(), "派单");

        if (doctorId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择要派单的医护人员");
        }
        SysUser doctor = userMapper.selectById(doctorId);
        if (doctor == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "医护人员不存在");
        }
        if (!SecurityUtils.ROLE_DOCTOR.equals(doctor.getRole())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "所选用户不是医护人员");
        }
        if (doctor.getStatus() != null && doctor.getStatus() == 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该医护人员账号已禁用，无法派单");
        }

        // 校验该医生在上门时间是否有可接单的排班
        DoctorSchedule schedule = doctorScheduleService.findAvailableSchedule(doctorId, appointment.getAppointmentTime());
        if (schedule == null) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "该医护人员在 " + appointment.getAppointmentTime() + " 没有可接单的排班（未排班 / 不在班次内 / 名额已满）");
        }

        // 改派：先释放原医生的名额
        boolean reassign = appointment.getDoctorId() != null
                && !Objects.equals(appointment.getDoctorId(), doctorId);
        if (reassign) {
            DoctorSchedule old = findScheduleIgnoringCapacity(appointment);
            if (old != null) {
                doctorScheduleService.updateBookedCount(old.getId(), -1);
            }
            log.info("改派预约, id={}, 原医生={}, 新医生={}", id, appointment.getDoctorId(), doctorId);
        }

        // 占用新医生名额（带条件更新，名额满会抛异常并回滚）
        doctorScheduleService.updateBookedCount(schedule.getId(), 1);

        Appointment update = new Appointment();
        update.setId(id);
        update.setDoctorId(doctorId);
        update.setStatus(Appointment.Status.DISPATCHED.getCode());
        update.setDispatchTime(LocalDateTime.now());
        updateById(update);

        String dispatchRemark = reassign
                ? "改派给「" + doctor.getRealName() + "」"
                : "指派给「" + doctor.getRealName() + "」";
        appointmentLogService.record(id, appointment.getAppointmentNo(),
                appointment.getStatus(), Appointment.Status.DISPATCHED.getCode(),
                reassign ? "改派" : "派单", dispatchRemark);
        log.info("派单成功, id={}, doctorId={}", id, doctorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void accept(Long id) {
        Appointment appointment = getById(id);
        if (appointment == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "预约单不存在");
        }
        assertTransition(appointment.getStatus(), Appointment.Status.ACCEPTED.getCode(), "接单");
        assertDoctorSelf(appointment, "接单");

        Appointment update = new Appointment();
        update.setId(id);
        update.setStatus(Appointment.Status.ACCEPTED.getCode());
        updateById(update);
        appointmentLogService.record(id, appointment.getAppointmentNo(),
                appointment.getStatus(), Appointment.Status.ACCEPTED.getCode(),
                "接单", "医护人员确认接单");
        log.info("接单成功, id={}, doctorId={}", id, appointment.getDoctorId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startExam(Long id) {
        Appointment appointment = getById(id);
        if (appointment == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "预约单不存在");
        }
        assertTransition(appointment.getStatus(), Appointment.Status.EXAMINING.getCode(), "开始体检");
        assertDoctorSelf(appointment, "开始体检");

        Appointment update = new Appointment();
        update.setId(id);
        update.setStatus(Appointment.Status.EXAMINING.getCode());
        updateById(update);
        appointmentLogService.record(id, appointment.getAppointmentNo(),
                appointment.getStatus(), Appointment.Status.EXAMINING.getCode(),
                "开始体检", "医护人员已上门，开始采集数据");
        log.info("开始体检, id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finish(Long id) {
        Appointment appointment = getById(id);
        if (appointment == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "预约单不存在");
        }
        assertTransition(appointment.getStatus(), Appointment.Status.FINISHED.getCode(), "完成体检");
        assertDoctorSelf(appointment, "完成体检");

        // 必须有体检报告才能完成
        Long reportCount = healthRecordMapper.selectCount(Wrappers.<HealthRecord>lambdaQuery()
                .eq(HealthRecord::getAppointmentId, id));
        if (reportCount == null || reportCount == 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "请先提交体检报告，再确认完成");
        }

        Appointment update = new Appointment();
        update.setId(id);
        update.setStatus(Appointment.Status.FINISHED.getCode());
        update.setFinishTime(LocalDateTime.now());
        updateById(update);
        appointmentLogService.record(id, appointment.getAppointmentNo(),
                appointment.getStatus(), Appointment.Status.FINISHED.getCode(),
                "完成", "体检报告已提交，服务结束");
        log.info("完成体检, id={}", id);
    }
}
