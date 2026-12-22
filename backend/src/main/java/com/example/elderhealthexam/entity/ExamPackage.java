package com.example.elderhealthexam.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 体检套餐表 exam_package。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("exam_package")
@Schema(description = "体检套餐")
public class ExamPackage extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 套餐名称 */
    @Schema(description = "套餐名称", example = "老年人基础体检套餐")
    private String packageName;

    /** 套餐编码 */
    @Schema(description = "套餐编码", example = "PKG_BASIC")
    private String packageCode;

    /** 套餐说明 */
    @Schema(description = "套餐说明")
    private String description;

    /** 包含的体检项目（逗号分隔或 JSON） */
    @Schema(description = "包含的体检项目")
    private String items;

    /** 价格 */
    @Schema(description = "价格（元）", example = "199.00")
    private BigDecimal price;

    /** 预计耗时（分钟） */
    @Schema(description = "预计耗时（分钟）", example = "60")
    private Integer duration;

    /** 适用人群说明 */
    @Schema(description = "适用人群说明")
    private String targetCrowd;

    /** 是否启用：1-启用，0-停用 */
    @Schema(description = "是否启用：1-启用，0-停用", example = "1")
    private Integer status;
}
