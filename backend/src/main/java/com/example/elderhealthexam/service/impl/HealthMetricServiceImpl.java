package com.example.elderhealthexam.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.HealthRecordDTO;
import com.example.elderhealthexam.entity.Elderly;
import com.example.elderhealthexam.entity.HealthMetric;
import com.example.elderhealthexam.entity.HealthRecord;
import com.example.elderhealthexam.mapper.ElderlyMapper;
import com.example.elderhealthexam.mapper.HealthMetricMapper;
import com.example.elderhealthexam.mapper.HealthRecordMapper;
import com.example.elderhealthexam.service.HealthMetricService;
import com.example.elderhealthexam.utils.SecurityUtils;
import com.example.elderhealthexam.vo.HealthTrendVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 健康指标跟踪服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HealthMetricServiceImpl extends ServiceImpl<HealthMetricMapper, HealthMetric>
        implements HealthMetricService {

    private final ElderlyMapper elderlyMapper;
    private final HealthRecordMapper healthRecordMapper;

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /**
     * 健康指标的读取权限校验。
     *
     * <p>健康指标属于高度敏感的个人医疗数据，必须按角色限定可见范围：</p>
     * <ul>
     *   <li>管理员：可查看任意老人（社区管理、统计需要）</li>
     *   <li>医护人员：可查看任意老人（上门前需了解病史与既往指标）</li>
     *   <li>老人/家属：<b>只能查看自己名下档案</b>的老人，否则 403</li>
     * </ul>
     *
     * <p>没有这道校验时，任何登录用户只要遍历 elderlyId 就能读取全社区老人的
     * 血压、血糖等健康数据，属于严重越权。</p>
     *
     * @param elderlyId 老人档案 ID
     */
    private void assertElderlyVisible(Long elderlyId) {
        if (elderlyId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "老人档案 ID 不能为空");
        }
        // 管理员与医护人员可查看全部
        if (SecurityUtils.isAdmin() || SecurityUtils.isDoctor()) {
            return;
        }
        Elderly elderly = elderlyMapper.selectById(elderlyId);
        if (elderly == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "老人档案不存在");
        }
        if (!Objects.equals(elderly.getUserId(), SecurityUtils.getCurrentUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该老人的健康指标");
        }
    }

    /** 按体检报告反查老人并校验可见性 */
    private void assertRecordVisible(Long recordId) {
        if (recordId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "体检报告 ID 不能为空");
        }
        HealthRecord record = healthRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检报告不存在");
        }
        assertElderlyVisible(record.getElderlyId());
    }

    /**
     * 指标定义：编码 → 名称/单位/参考范围。
     * 用 LinkedHashMap 保证趋势返回顺序稳定（按临床关注度排序）。
     */
    private static final Map<String, MetricDef> DEFS = new LinkedHashMap<>();

    static {
        DEFS.put("BP_HIGH", new MetricDef("收缩压", "mmHg", "90-139"));
        DEFS.put("BP_LOW", new MetricDef("舒张压", "mmHg", "60-89"));
        DEFS.put("HEART_RATE", new MetricDef("心率", "次/分", "60-100"));
        DEFS.put("BLOOD_SUGAR", new MetricDef("血糖", "mmol/L", "3.9-6.1"));
        DEFS.put("BMI", new MetricDef("体重指数", "—", "18.5-23.9"));
        DEFS.put("TEMPERATURE", new MetricDef("体温", "℃", "36.0-37.2"));
        DEFS.put("WEIGHT", new MetricDef("体重", "kg", "—"));
        DEFS.put("HEIGHT", new MetricDef("身高", "cm", "—"));
    }

    /** 指标定义 */
    private record MetricDef(String name, String unit, String normalRange) {
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int saveMetricsFromRecord(Long appointmentId, Long elderlyId, Long recordId,
                                     Long doctorId, HealthRecordDTO dto) {
        if (elderlyId == null || dto == null) {
            return 0;
        }
        LocalDateTime measuredAt = LocalDateTime.now();
        List<HealthMetric> metrics = new ArrayList<>();

        addMetric(metrics, elderlyId, appointmentId, recordId, doctorId, "HEIGHT", dto.getHeight(), measuredAt);
        addMetric(metrics, elderlyId, appointmentId, recordId, doctorId, "WEIGHT", dto.getWeight(), measuredAt);
        addMetric(metrics, elderlyId, appointmentId, recordId, doctorId, "BP_HIGH",
                toDecimal(dto.getBloodPressureHigh()), measuredAt);
        addMetric(metrics, elderlyId, appointmentId, recordId, doctorId, "BP_LOW",
                toDecimal(dto.getBloodPressureLow()), measuredAt);
        addMetric(metrics, elderlyId, appointmentId, recordId, doctorId, "HEART_RATE",
                toDecimal(dto.getHeartRate()), measuredAt);
        addMetric(metrics, elderlyId, appointmentId, recordId, doctorId, "BLOOD_SUGAR",
                dto.getBloodSugar(), measuredAt);
        addMetric(metrics, elderlyId, appointmentId, recordId, doctorId, "TEMPERATURE",
                dto.getTemperature(), measuredAt);
        // BMI：若报告未直接给出，则由身高体重计算
        BigDecimal bmi = (dto.getHeight() != null && dto.getWeight() != null)
                ? calcBmi(dto.getHeight(), dto.getWeight()) : null;
        addMetric(metrics, elderlyId, appointmentId, recordId, doctorId, "BMI", bmi, measuredAt);

        if (metrics.isEmpty()) {
            return 0;
        }
        // 逐条插入（MyBatis-Plus 的 saveBatch 对少量数据收益不大）
        metrics.forEach(this::save);
        log.info("体检指标入库, elderlyId={}, recordId={}, 条数={}", elderlyId, recordId, metrics.size());
        return metrics.size();
    }

    /** 组装一条指标记录（值为空则跳过） */
    private void addMetric(List<HealthMetric> out, Long elderlyId, Long appointmentId, Long recordId,
                           Long doctorId, String code, BigDecimal value, LocalDateTime measuredAt) {
        if (value == null) {
            return;
        }
        MetricDef def = DEFS.get(code);
        HealthMetric m = new HealthMetric();
        m.setElderlyId(elderlyId);
        m.setAppointmentId(appointmentId);
        m.setRecordId(recordId);
        m.setMetricCode(code);
        m.setMetricName(def == null ? code : def.name());
        m.setMetricValue(value);
        m.setUnit(def == null ? null : def.unit());
        m.setNormalRange(def == null ? null : def.normalRange());
        m.setAbnormalLevel(evaluateAbnormalLevel(code, value));
        m.setMeasuredAt(measuredAt);
        m.setDoctorId(doctorId);
        m.setDeleted(0);
        out.add(m);
    }

    private BigDecimal toDecimal(Integer v) {
        return v == null ? null : BigDecimal.valueOf(v);
    }

    private BigDecimal calcBmi(BigDecimal heightCm, BigDecimal weightKg) {
        if (heightCm == null || heightCm.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        BigDecimal h = heightCm.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
        return weightKg.divide(h.multiply(h), 2, RoundingMode.HALF_UP);
    }

    @Override
    public int evaluateAbnormalLevel(String code, BigDecimal value) {
        if (value == null || code == null) {
            return 0;
        }
        double v = value.doubleValue();
        return switch (code) {
            case "BP_HIGH" -> v < 90 ? 3 : (v <= 139 ? 0 : (v <= 159 ? 1 : 2));
            case "BP_LOW" -> v < 60 ? 3 : (v <= 89 ? 0 : (v <= 99 ? 1 : 2));
            case "HEART_RATE" -> v < 60 ? 3 : (v <= 100 ? 0 : 1);
            case "BLOOD_SUGAR" -> v < 3.9 ? 3 : (v <= 6.1 ? 0 : (v <= 7.0 ? 1 : 2));
            case "BMI" -> v < 18.5 ? 3 : (v <= 23.9 ? 0 : (v <= 27.9 ? 1 : 2));
            case "TEMPERATURE" -> v < 36.0 ? 3 : (v <= 37.2 ? 0 : 1);
            // 身高体重无绝对标准，视为正常（BMI 会反映问题）
            default -> 0;
        };
    }

    @Override
    public List<HealthTrendVO> listTrend(Long elderlyId) {
        assertElderlyVisible(elderlyId);
        List<HealthMetric> all = list(Wrappers.<HealthMetric>lambdaQuery()
                .eq(HealthMetric::getElderlyId, elderlyId)
                .orderByAsc(HealthMetric::getMeasuredAt)
                .orderByAsc(HealthMetric::getId));
        if (all.isEmpty()) {
            return Collections.emptyList();
        }

        // 按指标编码分组
        Map<String, List<HealthMetric>> grouped = new LinkedHashMap<>();
        for (String code : DEFS.keySet()) {
            grouped.put(code, new ArrayList<>());
        }
        for (HealthMetric m : all) {
            grouped.computeIfAbsent(m.getMetricCode(), k -> new ArrayList<>()).add(m);
        }

        List<HealthTrendVO> result = new ArrayList<>();
        grouped.forEach((code, metrics) -> {
            if (metrics.isEmpty()) {
                return;
            }
            // 保证按时间升序
            metrics.sort(Comparator.comparing(HealthMetric::getMeasuredAt,
                    Comparator.nullsLast(Comparator.naturalOrder())));

            HealthTrendVO vo = new HealthTrendVO();
            vo.setMetricCode(code);
            HealthMetric last = metrics.get(metrics.size() - 1);
            vo.setMetricName(last.getMetricName());
            vo.setUnit(last.getUnit());
            vo.setNormalRange(last.getNormalRange());
            vo.setCount(metrics.size());
            vo.setLatestValue(last.getMetricValue());
            vo.setLatestAbnormalLevel(last.getAbnormalLevel());

            BigDecimal max = metrics.stream().map(HealthMetric::getMetricValue).max(BigDecimal::compareTo).orElse(null);
            BigDecimal min = metrics.stream().map(HealthMetric::getMetricValue).min(BigDecimal::compareTo).orElse(null);
            vo.setMaxValue(max);
            vo.setMinValue(min);

            BigDecimal sum = metrics.stream().map(HealthMetric::getMetricValue)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            vo.setAvgValue(sum.divide(BigDecimal.valueOf(metrics.size()), 2, RoundingMode.HALF_UP));

            vo.setAbnormalCount((int) metrics.stream()
                    .filter(m -> m.getAbnormalLevel() != null && m.getAbnormalLevel() > 0)
                    .count());

            // 数据点
            List<HealthTrendVO.Point> points = new ArrayList<>();
            for (HealthMetric m : metrics) {
                HealthTrendVO.Point p = new HealthTrendVO.Point();
                p.setMeasuredAt(m.getMeasuredAt() == null ? null : m.getMeasuredAt().format(TIME_FMT));
                p.setValue(m.getMetricValue());
                p.setAbnormalLevel(m.getAbnormalLevel());
                points.add(p);
            }
            vo.setPoints(points);

            // 趋势判定：最新值与「此前均值」比较，变化超 5% 视为上升/下降
            if (metrics.size() >= 2) {
                BigDecimal lastValue = last.getMetricValue();
                List<HealthMetric> previous = metrics.subList(0, metrics.size() - 1);
                BigDecimal prevSum = previous.stream().map(HealthMetric::getMetricValue)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal prevAvg = prevSum.divide(BigDecimal.valueOf(previous.size()), 2, RoundingMode.HALF_UP);
                BigDecimal diff = lastValue.subtract(prevAvg);
                BigDecimal ratio = prevAvg.compareTo(BigDecimal.ZERO) == 0
                        ? BigDecimal.ZERO
                        : diff.divide(prevAvg, 4, RoundingMode.HALF_UP).abs();
                if (ratio.compareTo(new BigDecimal("0.05")) < 0) {
                    vo.setTrend("stable");
                    vo.setTrendDesc("基本平稳");
                } else if (diff.compareTo(BigDecimal.ZERO) > 0) {
                    vo.setTrend("up");
                    vo.setTrendDesc("较此前平均上升 " + toPercent(ratio));
                } else {
                    vo.setTrend("down");
                    vo.setTrendDesc("较此前平均下降 " + toPercent(ratio));
                }
            } else {
                vo.setTrend("stable");
                vo.setTrendDesc("数据点不足，暂无法判断趋势");
            }
            result.add(vo);
        });
        return result;
    }

    private String toPercent(BigDecimal ratio) {
        return ratio.multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP) + "%";
    }

    @Override
    public List<HealthMetric> listHistory(Long elderlyId, String metricCode) {
        assertElderlyVisible(elderlyId);
        return list(Wrappers.<HealthMetric>lambdaQuery()
                .eq(HealthMetric::getElderlyId, elderlyId)
                .eq(metricCode != null && !metricCode.isBlank(), HealthMetric::getMetricCode, metricCode)
                .orderByAsc(HealthMetric::getMeasuredAt)
                .orderByAsc(HealthMetric::getId));
    }

    @Override
    public List<HealthMetric> listByRecord(Long recordId) {
        assertRecordVisible(recordId);
        return list(Wrappers.<HealthMetric>lambdaQuery()
                .eq(HealthMetric::getRecordId, recordId)
                .orderByAsc(HealthMetric::getId));
    }
}
