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
 * 体检报告表 health_record。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("health_record")
@Schema(description = "体检报告")
public class HealthRecord extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 关联预约单 ID */
    @Schema(description = "关联预约单 ID")
    private Long appointmentId;

    /** 老人 ID */
    @Schema(description = "老人 ID")
    private Long elderlyId;

    /** 出具体检报告的医护人员 ID */
    @Schema(description = "出具体检报告的医护人员 ID")
    private Long doctorId;

    /** 报告编号 */
    @Schema(description = "报告编号", example = "RPT202501010001")
    private String reportNo;

    // ==================== 体征数据 ====================

    /** 身高（cm） */
    @Schema(description = "身高（cm）", example = "168.5")
    private BigDecimal height;

    /** 体重（kg） */
    @Schema(description = "体重（kg）", example = "65.20")
    private BigDecimal weight;

    /** 体重指数 BMI */
    @Schema(description = "体重指数 BMI", example = "22.96")
    private BigDecimal bmi;

    /** 收缩压（高压 mmHg） */
    @Schema(description = "收缩压（mmHg）", example = "130")
    private Integer bloodPressureHigh;

    /** 舒张压（低压 mmHg） */
    @Schema(description = "舒张压（mmHg）", example = "85")
    private Integer bloodPressureLow;

    /** 心率（次/分） */
    @Schema(description = "心率（次/分）", example = "76")
    private Integer heartRate;

    /** 血糖（mmol/L） */
    @Schema(description = "血糖（mmol/L）", example = "5.60")
    private BigDecimal bloodSugar;

    /** 体温（℃） */
    @Schema(description = "体温（℃）", example = "36.50")
    private BigDecimal temperature;

    // ==================== 结论 ====================

    /** 体检结论 / 总体评估 */
    @Schema(description = "体检结论 / 总体评估")
    private String conclusion;

    /** 健康指导建议 */
    @Schema(description = "健康指导建议")
    private String suggestion;

    /** 异常项提示 */
    @Schema(description = "异常项提示")
    private String abnormalItems;

    /** 报告附件地址（PDF/图片） */
    @Schema(description = "报告附件地址")
    private String reportUrl;

    /** 报告出具时间 */
    @Schema(description = "报告出具时间")
    private LocalDateTime reportTime;
}
