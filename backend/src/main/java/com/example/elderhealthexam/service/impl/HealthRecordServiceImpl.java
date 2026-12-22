package com.example.elderhealthexam.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.HealthRecordDTO;
import com.example.elderhealthexam.dto.HealthRecordQuery;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.Elderly;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.entity.HealthRecord;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.mapper.AppointmentMapper;
import com.example.elderhealthexam.mapper.ElderlyMapper;
import com.example.elderhealthexam.mapper.ExamPackageMapper;
import com.example.elderhealthexam.mapper.HealthRecordMapper;
import com.example.elderhealthexam.mapper.UserMapper;
import com.example.elderhealthexam.service.AppointmentService;
import com.example.elderhealthexam.service.HealthMetricService;
import com.example.elderhealthexam.service.HealthRecordService;
import com.example.elderhealthexam.utils.SecurityUtils;
import com.example.elderhealthexam.vo.HealthRecordVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 体检报告服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HealthRecordServiceImpl extends ServiceImpl<HealthRecordMapper, HealthRecord>
        implements HealthRecordService {

    private final AppointmentMapper appointmentMapper;
    private final ElderlyMapper elderlyMapper;
    private final UserMapper userMapper;
    private final ExamPackageMapper examPackageMapper;
    private final AppointmentService appointmentService;
    /** 报告提交后把体征数据拆解为结构化指标，供趋势分析 */
    private final HealthMetricService healthMetricService;

    @Override
    public Page<HealthRecordVO> pageRecord(HealthRecordQuery query) {
        LambdaQueryWrapper<HealthRecord> wrapper = Wrappers.<HealthRecord>lambdaQuery()
                .eq(query.getElderlyId() != null, HealthRecord::getElderlyId, query.getElderlyId())
                .eq(query.getDoctorId() != null, HealthRecord::getDoctorId, query.getDoctorId())
                .eq(query.getAppointmentId() != null, HealthRecord::getAppointmentId, query.getAppointmentId())
                .ge(query.getStartDate() != null, HealthRecord::getReportTime,
                        query.getStartDate() == null ? null : query.getStartDate().atStartOfDay())
                .le(query.getEndDate() != null, HealthRecord::getReportTime,
                        query.getEndDate() == null ? null : query.getEndDate().atTime(23, 59, 59))
                .orderByDesc(HealthRecord::getId);

        if (org.springframework.util.StringUtils.hasText(query.getKeyword())) {
            wrapper.like(HealthRecord::getReportNo, query.getKeyword().trim());
        }

        // 数据权限
        if (SecurityUtils.isDoctor()) {
            wrapper.eq(HealthRecord::getDoctorId, SecurityUtils.getCurrentUserId());
        } else if (SecurityUtils.isElder()) {
            List<Long> myElderlyIds = elderlyMapper.selectList(Wrappers.<Elderly>lambdaQuery()
                            .select(Elderly::getId)
                            .eq(Elderly::getUserId, SecurityUtils.getCurrentUserId()))
                    .stream().map(Elderly::getId).toList();
            if (myElderlyIds.isEmpty()) {
                // 没有档案则返回空结果
                Page<HealthRecordVO> empty = new Page<>(query.getCurrent(), query.getSize(), 0);
                empty.setRecords(Collections.emptyList());
                return empty;
            }
            wrapper.in(HealthRecord::getElderlyId, myElderlyIds);
        }

        Page<HealthRecord> entityPage = page(new Page<>(query.getCurrent(), query.getSize()), wrapper);
        return toVoPage(entityPage);
    }

    /** 批量转换 VO 并补充关联信息 */
    private Page<HealthRecordVO> toVoPage(Page<HealthRecord> entityPage) {
        Page<HealthRecordVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        List<HealthRecord> records = entityPage.getRecords();
        if (records.isEmpty()) {
            voPage.setRecords(Collections.emptyList());
            return voPage;
        }

        List<Long> elderlyIds = records.stream().map(HealthRecord::getElderlyId).filter(Objects::nonNull).distinct().toList();
        List<Long> doctorIds = records.stream().map(HealthRecord::getDoctorId).filter(Objects::nonNull).distinct().toList();
        List<Long> appointmentIds = records.stream().map(HealthRecord::getAppointmentId).filter(Objects::nonNull).distinct().toList();

        Map<Long, Elderly> elderlyById = elderlyIds.isEmpty() ? Collections.emptyMap()
                : elderlyMapper.selectBatchIds(elderlyIds).stream()
                        .collect(Collectors.toMap(Elderly::getId, e -> e, (a, b) -> a));
        Map<Long, SysUser> doctorById = doctorIds.isEmpty() ? Collections.emptyMap()
                : userMapper.selectBatchIds(doctorIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, u -> u, (a, b) -> a));
        Map<Long, Appointment> appointmentById = appointmentIds.isEmpty() ? Collections.emptyMap()
                : appointmentMapper.selectBatchIds(appointmentIds).stream()
                        .collect(Collectors.toMap(Appointment::getId, a -> a, (a, b) -> a));

        // 套餐名需要经过预约单二次关联
        List<Long> packageIds = appointmentById.values().stream()
                .map(Appointment::getPackageId).filter(Objects::nonNull).distinct().toList();
        Map<Long, ExamPackage> packageById = packageIds.isEmpty() ? Collections.emptyMap()
                : examPackageMapper.selectBatchIds(packageIds).stream()
                        .collect(Collectors.toMap(ExamPackage::getId, p -> p, (a, b) -> a));

        voPage.setRecords(records.stream().map(r -> {
            HealthRecordVO vo = new HealthRecordVO();
            BeanUtils.copyProperties(r, vo);
            vo.setBmiLabel(bmiLabel(r.getBmi()));
            vo.setBloodPressureLabel(bpLabel(r.getBloodPressureHigh(), r.getBloodPressureLow()));

            Elderly e = r.getElderlyId() == null ? null : elderlyById.get(r.getElderlyId());
            if (e != null) {
                vo.setElderlyName(e.getName());
                vo.setElderlyAge(e.getBirthDate() == null ? null
                        : Period.between(e.getBirthDate(), LocalDate.now()).getYears());
                vo.setElderlyGenderLabel(e.getGender() == null ? "未知" : (e.getGender() == 1 ? "男" : "女"));
            }
            SysUser d = r.getDoctorId() == null ? null : doctorById.get(r.getDoctorId());
            if (d != null) {
                vo.setDoctorName(d.getRealName());
            }
            Appointment a = r.getAppointmentId() == null ? null : appointmentById.get(r.getAppointmentId());
            if (a != null) {
                vo.setAppointmentNo(a.getAppointmentNo());
                ExamPackage p = a.getPackageId() == null ? null : packageById.get(a.getPackageId());
                if (p != null) {
                    vo.setPackageName(p.getPackageName());
                }
            }
            return vo;
        }).toList());
        return voPage;
    }

    /** BMI 评价（中国成人标准） */
    private String bmiLabel(BigDecimal bmi) {
        if (bmi == null) {
            return null;
        }
        double v = bmi.doubleValue();
        if (v < 18.5) {
            return "偏瘦";
        }
        if (v < 24) {
            return "正常";
        }
        if (v < 28) {
            return "超重";
        }
        return "肥胖";
    }

    /** 血压评价（简化判定） */
    private String bpLabel(Integer high, Integer low) {
        if (high == null || low == null) {
            return null;
        }
        if (high >= 140 || low >= 90) {
            return "偏高";
        }
        if (high < 90 || low < 60) {
            return "偏低";
        }
        return "正常";
    }

    @Override
    public HealthRecordVO getDetail(Long id) {
        HealthRecord record = getById(id);
        if (record == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检报告不存在");
        }
        // 数据权限复用预约单的校验逻辑
        Appointment appointment = appointmentMapper.selectById(record.getAppointmentId());
        if (appointment != null) {
            appointmentService.getDetail(appointment.getId());
        }

        Page<HealthRecord> single = new Page<>(1, 1, 1);
        single.setRecords(List.of(record));
        return toVoPage(single).getRecords().get(0);
    }

    @Override
    public HealthRecordVO getByAppointmentId(Long appointmentId) {
        if (appointmentId == null) {
            return null;
        }
        // 先校验对该预约单的可见性（越权抛 403），避免凭 appointmentId 遍历他人报告。
        // getDetail 内部已按角色校验：管理员全部 / 医生仅本人 / 老人仅自己名下。
        appointmentService.getDetail(appointmentId);

        HealthRecord record = getOne(Wrappers.<HealthRecord>lambdaQuery()
                .eq(HealthRecord::getAppointmentId, appointmentId)
                .last("LIMIT 1"));
        if (record == null) {
            return null;
        }
        Page<HealthRecord> single = new Page<>(1, 1, 1);
        single.setRecords(List.of(record));
        return toVoPage(single).getRecords().get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submitRecord(HealthRecordDTO dto) {
        Appointment appointment = appointmentMapper.selectById(dto.getAppointmentId());
        if (appointment == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "预约单不存在");
        }

        // 只有已派单的医护人员可提交
        if (SecurityUtils.isDoctor()
                && !Objects.equals(appointment.getDoctorId(), SecurityUtils.getCurrentUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "该预约单未派给您，无法提交报告");
        }
        if (!SecurityUtils.isDoctor() && !SecurityUtils.isAdmin()) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有医护人员可以提交体检报告");
        }

        // 一笔预约只能有一份报告。
        // 必须先判重再判状态：预约提交报告后会自动流转为「已完成」，
        // 若顺序颠倒，重复提交会先撞上状态校验，返回与事实不符的提示。
        Long exists = count(Wrappers.<HealthRecord>lambdaQuery()
                .eq(HealthRecord::getAppointmentId, dto.getAppointmentId()));
        if (exists != null && exists > 0) {
            throw new BusinessException(ResultCode.DATA_DUPLICATE, "该预约单已有体检报告，请使用修改功能");
        }

        // 状态必须是「已接单」或「体检中」
        Integer st = appointment.getStatus();
        if (!Appointment.Status.ACCEPTED.getCode().equals(st)
                && !Appointment.Status.EXAMINING.getCode().equals(st)) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "当前预约状态不允许提交报告，请先接单并开始体检");
        }

        HealthRecord record = new HealthRecord();
        BeanUtils.copyProperties(dto, record);
        record.setId(null);
        record.setElderlyId(appointment.getElderlyId());
        record.setDoctorId(appointment.getDoctorId() != null
                ? appointment.getDoctorId() : SecurityUtils.getCurrentUserId());
        record.setReportNo(generateReportNo());
        record.setReportTime(LocalDateTime.now());
        record.setBmi(calcBmi(dto.getHeight(), dto.getWeight()));
        record.setDeleted(0);
        save(record);

        // 把体征数据拆解为结构化健康指标入库，支持后续趋势分析。
        // BMI 用入库后的最终值（可能由身高体重计算得出），保证指标与报告一致。
        HealthRecordDTO metricDto = new HealthRecordDTO();
        BeanUtils.copyProperties(dto, metricDto);
        metricDto.setHeight(record.getHeight());
        metricDto.setWeight(record.getWeight());
        int metricCount = healthMetricService.saveMetricsFromRecord(
                appointment.getId(), record.getElderlyId(), record.getId(),
                record.getDoctorId(), metricDto);
        log.info("体检指标入库, recordId={}, 条数={}", record.getId(), metricCount);

        // 提交报告后自动把预约流转为「已完成」
        if (Appointment.Status.ACCEPTED.getCode().equals(st)) {
            // 先进入体检中，再完成，保证状态机路径完整
            appointmentService.startExam(appointment.getId());
        }
        appointmentService.finish(appointment.getId());

        log.info("提交体检报告, id={}, appointmentId={}, reportNo={}",
                record.getId(), appointment.getId(), record.getReportNo());
        return record.getId();
    }

    /** 报告编号：RPT + yyyyMMdd + 6 位序列 */
    private String generateReportNo() {
        String prefix = "RPT" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        for (int i = 0; i < 20; i++) {
            Long todayCount = count(Wrappers.<HealthRecord>lambdaQuery()
                    .likeRight(HealthRecord::getReportNo, prefix));
            long seq = (todayCount == null ? 0 : todayCount) + 1 + i;
            String no = prefix + String.format("%06d", seq);
            Long exists = count(Wrappers.<HealthRecord>lambdaQuery().eq(HealthRecord::getReportNo, no));
            if (exists == null || exists == 0) {
                return no;
            }
        }
        return prefix + System.currentTimeMillis() % 1000000;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRecord(HealthRecordDTO dto) {
        // 报告修改通过 appointmentId 定位
        HealthRecord existing = getOne(Wrappers.<HealthRecord>lambdaQuery()
                .eq(HealthRecord::getAppointmentId, dto.getAppointmentId())
                .last("LIMIT 1"));
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检报告不存在");
        }
        if (!SecurityUtils.isAdmin()
                && !Objects.equals(existing.getDoctorId(), SecurityUtils.getCurrentUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只能修改自己出具的体检报告");
        }

        HealthRecord update = new HealthRecord();
        BeanUtils.copyProperties(dto, update);
        update.setId(existing.getId());
        update.setAppointmentId(null);
        update.setElderlyId(null);
        update.setDoctorId(null);
        update.setReportNo(null);
        update.setBmi(calcBmi(dto.getHeight(), dto.getWeight()));
        updateById(update);
        log.info("修改体检报告, id={}", existing.getId());
    }

    @Override
    public BigDecimal calcBmi(BigDecimal heightCm, BigDecimal weightKg) {
        if (heightCm == null || weightKg == null
                || heightCm.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        // BMI = 体重(kg) / (身高(m))^2
        BigDecimal heightM = heightCm.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
        return weightKg.divide(heightM.multiply(heightM), 2, RoundingMode.HALF_UP);
    }
}
