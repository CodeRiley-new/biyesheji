package com.example.elderhealthexam.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 体检报告返回体。
 */
@Data
@Schema(description = "体检报告详情")
public class HealthRecordVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID")
    private Long id;

    @Schema(description = "关联预约单 ID")
    private Long appointmentId;

    @Schema(description = "预约单号")
    private String appointmentNo;

    @Schema(description = "报告编号")
    private String reportNo;

    @Schema(description = "老人 ID")
    private Long elderlyId;

    @Schema(description = "老人姓名")
    private String elderlyName;

    @Schema(description = "老人年龄")
    private Integer elderlyAge;

    @Schema(description = "老人性别文本")
    private String elderlyGenderLabel;

    @Schema(description = "医护人员 ID")
    private Long doctorId;

    @Schema(description = "医护人员姓名")
    private String doctorName;

    @Schema(description = "体检套餐名称")
    private String packageName;

    // ==================== 体征数据 ====================

    @Schema(description = "身高（cm）")
    private BigDecimal height;

    @Schema(description = "体重（kg）")
    private BigDecimal weight;

    @Schema(description = "BMI")
    private BigDecimal bmi;

    @Schema(description = "BMI 评价文本")
    private String bmiLabel;

    @Schema(description = "收缩压（mmHg）")
    private Integer bloodPressureHigh;

    @Schema(description = "舒张压（mmHg）")
    private Integer bloodPressureLow;

    @Schema(description = "血压评价文本")
    private String bloodPressureLabel;

    @Schema(description = "心率（次/分）")
    private Integer heartRate;

    @Schema(description = "血糖（mmol/L）")
    private BigDecimal bloodSugar;

    @Schema(description = "体温（℃）")
    private BigDecimal temperature;

    // ==================== 结论 ====================

    @Schema(description = "体检结论")
    private String conclusion;

    @Schema(description = "健康指导建议")
    private String suggestion;

    @Schema(description = "异常项提示")
    private String abnormalItems;

    @Schema(description = "报告附件地址")
    private String reportUrl;

    @Schema(description = "报告出具时间")
    private LocalDateTime reportTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
