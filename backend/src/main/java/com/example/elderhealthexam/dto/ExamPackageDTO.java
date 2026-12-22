package com.example.elderhealthexam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 体检套餐新增 / 修改参数。
 */
@Data
@Schema(description = "体检套餐参数")
public class ExamPackageDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID（修改时必填）")
    private Long id;

    @NotBlank(message = "套餐名称不能为空")
    @Size(max = 64, message = "套餐名称不能超过 64 位")
    @Schema(description = "套餐名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "老年人基础体检套餐")
    private String packageName;

    @Size(max = 32, message = "套餐编码不能超过 32 位")
    @Schema(description = "套餐编码（唯一，不填自动生成）", example = "PKG_BASIC")
    private String packageCode;

    @Size(max = 500, message = "套餐说明不能超过 500 位")
    @Schema(description = "套餐说明")
    private String description;

    @Size(max = 1000, message = "体检项目不能超过 1000 位")
    @Schema(description = "包含的体检项目（逗号分隔）")
    private String items;

    @DecimalMin(value = "0", message = "价格不能为负数")
    @Schema(description = "价格（元）", example = "199.00")
    private BigDecimal price;

    @Min(value = 1, message = "预计耗时至少 1 分钟")
    @Schema(description = "预计耗时（分钟）", example = "60")
    private Integer duration;

    @Size(max = 255, message = "适用人群不能超过 255 位")
    @Schema(description = "适用人群说明")
    private String targetCrowd;

    @Schema(description = "是否启用：1-启用，0-停用", example = "1")
    private Integer status;

    /**
     * 套餐包含的体检项目 ID 列表。
     *
     * <p>提交后由服务层重建 {@code exam_package_item} 关联记录，
     * 实现「一个套餐包含多个项目」的多对多关系。</p>
     *
     * <p>约定：{@code null} 表示不修改项目组成；空数组表示清空所有项目。</p>
     */
    @Schema(description = "包含的体检项目 ID 列表（null 表示不修改，空数组表示清空）",
            example = "[1, 2, 3]")
    private java.util.List<Long> itemIds;
}
