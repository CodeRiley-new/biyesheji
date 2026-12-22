package com.example.elderhealthexam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 体检项目新增 / 修改参数。
 */
@Data
@Schema(description = "体检项目参数")
public class ExamItemDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID（修改时必填）")
    private Long id;

    @Size(max = 32, message = "项目编码不能超过 32 位")
    @Pattern(regexp = "^$|^[A-Za-z0-9_]+$", message = "项目编码只能包含字母、数字和下划线")
    @Schema(description = "项目编码（不填自动生成）", example = "BP")
    private String itemCode;

    @NotBlank(message = "项目名称不能为空")
    @Size(max = 64, message = "项目名称不能超过 64 位")
    @Schema(description = "项目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "血压测量")
    private String itemName;

    @Schema(description = "项目分类", example = "基础检查",
            allowableValues = {"基础检查", "化验", "影像", "功能检查", "中医体质"})
    private String itemCategory;

    @Size(max = 16, message = "单位不能超过 16 位")
    @Schema(description = "计量单位", example = "mmHg")
    private String unit;

    @Size(max = 128, message = "参考范围不能超过 128 位")
    @Schema(description = "参考范围", example = "90-139")
    private String referenceRange;

    @Size(max = 500, message = "项目说明不能超过 500 位")
    @Schema(description = "项目说明")
    private String description;

    @DecimalMin(value = "0", message = "价格不能为负数")
    @Schema(description = "单项价格（元）", example = "10.00")
    private BigDecimal price;

    @Min(value = 1, message = "耗时至少 1 分钟")
    @Schema(description = "单项耗时（分钟）", example = "5")
    private Integer duration;

    @Min(value = 0, message = "取值 0 或 1")
    @Max(value = 1, message = "取值 0 或 1")
    @Schema(description = "是否需空腹：1-是，0-否", example = "0")
    private Integer needFasting;

    @Min(value = 0, message = "取值 0 或 1")
    @Max(value = 1, message = "取值 0 或 1")
    @Schema(description = "状态：1-启用，0-停用", example = "1")
    private Integer status;

    @Schema(description = "排序号，越小越靠前", example = "30")
    private Integer sortOrder;
}
