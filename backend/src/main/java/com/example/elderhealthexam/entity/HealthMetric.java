package com.example.elderhealthexam.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 健康指标跟踪表 health_metric。
 *
 * <p>一次体检会产生多条指标记录（收缩压、舒张压、心率、血糖、BMI 等）。
 * 相比体检报告里的文本字段，结构化指标可以按时间维度做趋势分析，
 * 例如「张大爷近半年收缩压变化」「血糖是否持续偏高」。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("health_metric")
@Schema(description = "健康指标")
public class HealthMetric extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 老人 ID */
    @Schema(description = "老人 ID")
    private Long elderlyId;

    /** 来源预约单 ID */
    @Schema(description = "来源预约单 ID")
    private Long appointmentId;

    /** 来源体检报告 ID */
    @Schema(description = "来源体检报告 ID")
    private Long recordId;

    /** 指标编码 */
    @Schema(description = "指标编码", example = "BP_HIGH")
    private String metricCode;

    /** 指标名称（冗余） */
    @Schema(description = "指标名称", example = "收缩压")
    private String metricName;

    /** 指标值 */
    @Schema(description = "指标值", example = "145.00")
    private BigDecimal metricValue;

    /** 单位 */
    @Schema(description = "单位", example = "mmHg")
    private String unit;

    /** 当次参考范围 */
    @Schema(description = "当次参考范围", example = "90-139")
    private String normalRange;

    /** 异常等级：0-正常，1-偏高，2-偏高较多，3-偏低 */
    @Schema(description = "异常等级：0-正常，1-偏高，2-偏高较多，3-偏低", example = "1")
    private Integer abnormalLevel;

    /** 测量时间 */
    @Schema(description = "测量时间")
    private LocalDateTime measuredAt;

    /** 记录医生 ID */
    @Schema(description = "记录医生 ID")
    private Long doctorId;

    /** 备注 */
    @Schema(description = "备注")
    private String remark;
}
