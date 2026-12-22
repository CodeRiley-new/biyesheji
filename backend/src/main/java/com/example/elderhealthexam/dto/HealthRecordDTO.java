package com.example.elderhealthexam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 体检报告提交参数。
 *
 * <p>由接单的医护人员在上门体检完成后填写。体征字段全部选填，
 * 但至少要有结论或一项体征数据，避免提交空报告。</p>
 */
@Data
@Schema(description = "体检报告参数")
public class HealthRecordDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @NotNull(message = "预约单 ID 不能为空")
    @Schema(description = "关联预约单 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long appointmentId;

    // ==================== 体征数据 ====================

    @DecimalMin(value = "0", message = "身高不能为负数")
    @DecimalMax(value = "300", message = "身高数值不合理")
    @Schema(description = "身高（cm）", example = "170.00")
    private BigDecimal height;

    @DecimalMin(value = "0", message = "体重不能为负数")
    @DecimalMax(value = "500", message = "体重数值不合理")
    @Schema(description = "体重（kg）", example = "68.50")
    private BigDecimal weight;

    @Min(value = 0, message = "收缩压不能为负数")
    @Max(value = 400, message = "收缩压数值不合理")
    @Schema(description = "收缩压（高压 mmHg）", example = "130")
    private Integer bloodPressureHigh;

    @Min(value = 0, message = "舒张压不能为负数")
    @Max(value = 300, message = "舒张压数值不合理")
    @Schema(description = "舒张压（低压 mmHg）", example = "85")
    private Integer bloodPressureLow;

    @Min(value = 0, message = "心率不能为负数")
    @Max(value = 400, message = "心率数值不合理")
    @Schema(description = "心率（次/分）", example = "76")
    private Integer heartRate;

    @DecimalMin(value = "0", message = "血糖不能为负数")
    @DecimalMax(value = "100", message = "血糖数值不合理")
    @Schema(description = "血糖（mmol/L）", example = "5.60")
    private BigDecimal bloodSugar;

    @DecimalMin(value = "0", message = "体温不能为负数")
    @DecimalMax(value = "50", message = "体温数值不合理")
    @Schema(description = "体温（℃）", example = "36.50")
    private BigDecimal temperature;

    // ==================== 结论 ====================

    @NotBlank(message = "体检结论不能为空")
    @Size(max = 1000, message = "体检结论不能超过 1000 位")
    @Schema(description = "体检结论 / 总体评估", requiredMode = Schema.RequiredMode.REQUIRED)
    private String conclusion;

    @Size(max = 1000, message = "健康指导建议不能超过 1000 位")
    @Schema(description = "健康指导建议")
    private String suggestion;

    @Size(max = 500, message = "异常项提示不能超过 500 位")
    @Schema(description = "异常项提示")
    private String abnormalItems;

    @Size(max = 255, message = "报告附件地址过长")
    @Schema(description = "报告附件地址（可先调用上传接口获取）")
    private String reportUrl;
}
