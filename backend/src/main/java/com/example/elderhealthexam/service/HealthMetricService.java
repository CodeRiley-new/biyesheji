package com.example.elderhealthexam.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.example.elderhealthexam.dto.HealthRecordDTO;
import com.example.elderhealthexam.entity.HealthMetric;
import com.example.elderhealthexam.vo.HealthTrendVO;

import java.util.List;

/**
 * 健康指标跟踪服务。
 *
 * <p>体检报告提交后，把报告中的体征数据拆解为结构化指标入库，
 * 从而支持「同一老人多次体检的同一指标随时间变化」的趋势分析。</p>
 */
public interface HealthMetricService extends IService<HealthMetric> {

    /**
     * 从体检报告数据中提取指标并入库。
     *
     * <p>会按指标各自的标准判定异常等级（偏高/偏低），
     * 并记录测量时间与参考范围，保证历史数据可追溯。</p>
     *
     * @param appointmentId 来源预约单 ID
     * @param elderlyId     老人 ID
     * @param recordId      来源体检报告 ID
     * @param doctorId      记录医生 ID
     * @param dto           体检报告数据
     * @return 入库的指标条数
     */
    int saveMetricsFromRecord(Long appointmentId, Long elderlyId, Long recordId,
                              Long doctorId, HealthRecordDTO dto);

    /**
     * 查询某位老人的全部指标趋势（按指标分组）。
     *
     * @param elderlyId 老人 ID
     * @return 各指标的趋势数据
     */
    List<HealthTrendVO> listTrend(Long elderlyId);

    /**
     * 查询某位老人某个指标的历史记录（按时间升序）。
     *
     * @param elderlyId  老人 ID
     * @param metricCode 指标编码，可空表示全部
     * @return 指标记录列表
     */
    List<HealthMetric> listHistory(Long elderlyId, String metricCode);

    /**
     * 查询某次体检报告产生的指标。
     *
     * @param recordId 体检报告 ID
     * @return 指标列表
     */
    List<HealthMetric> listByRecord(Long recordId);

    /**
     * 判定某个指标的异常等级。
     *
     * @param metricCode 指标编码
     * @param value      指标值
     * @return 0-正常，1-偏高，2-偏高较多，3-偏低
     */
    int evaluateAbnormalLevel(String metricCode, java.math.BigDecimal value);
}
