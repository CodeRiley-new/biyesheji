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
 * 体检项目字典表 exam_item。
 *
 * <p>体检项目是「可复用的原子项」，例如「血压测量」「血糖检测」。
 * 套餐（{@link ExamPackage}）通过 {@link ExamPackageItem} 组合引用多个项目，
 * 形成真实的多对多关系，而不是把项目名拼成一段文本。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("exam_item")
@Schema(description = "体检项目")
public class ExamItem extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 项目编码（唯一） */
    @Schema(description = "项目编码，唯一", example = "BP")
    private String itemCode;

    /** 项目名称 */
    @Schema(description = "项目名称", example = "血压测量")
    private String itemName;

    /** 项目分类 */
    @Schema(description = "项目分类", example = "基础检查",
            allowableValues = {"基础检查", "化验", "影像", "功能检查", "中医体质"})
    private String itemCategory;

    /** 计量单位 */
    @Schema(description = "计量单位", example = "mmHg")
    private String unit;

    /** 参考范围 */
    @Schema(description = "参考范围", example = "收缩压 90-139 / 舒张压 60-89")
    private String referenceRange;

    /** 项目说明 */
    @Schema(description = "项目说明")
    private String description;

    /** 单项价格 */
    @Schema(description = "单项价格（元）", example = "10.00")
    private BigDecimal price;

    /** 单项耗时（分钟） */
    @Schema(description = "单项耗时（分钟）", example = "5")
    private Integer duration;

    /** 是否需空腹：1-是，0-否 */
    @Schema(description = "是否需空腹：1-是，0-否", example = "0")
    private Integer needFasting;

    /** 状态：1-启用，0-停用 */
    @Schema(description = "状态：1-启用，0-停用", example = "1")
    private Integer status;

    /** 排序号 */
    @Schema(description = "排序号，越小越靠前", example = "30")
    private Integer sortOrder;
}
