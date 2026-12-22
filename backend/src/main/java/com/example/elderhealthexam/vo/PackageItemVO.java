package com.example.elderhealthexam.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 套餐内的项目明细。
 *
 * <p>由「套餐-项目关联表」联查「体检项目字典表」得到，
 * 让套餐从「一串项目名文本」变成结构化的项目清单。</p>
 */
@Data
@Schema(description = "套餐内项目明细")
public class PackageItemVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "关联记录 ID")
    private Long id;

    @Schema(description = "体检项目 ID")
    private Long itemId;

    @Schema(description = "项目编码")
    private String itemCode;

    @Schema(description = "项目名称")
    private String itemName;

    @Schema(description = "项目分类")
    private String itemCategory;

    @Schema(description = "计量单位")
    private String unit;

    @Schema(description = "参考范围")
    private String referenceRange;

    @Schema(description = "单项价格")
    private BigDecimal price;

    @Schema(description = "单项耗时（分钟）")
    private Integer duration;

    @Schema(description = "是否需空腹：1-是，0-否")
    private Integer needFasting;

    @Schema(description = "该项目在套餐中的数量")
    private Integer quantity;

    @Schema(description = "是否必做：1-必做，0-可选")
    private Integer isRequired;

    @Schema(description = "套餐内展示顺序")
    private Integer sortOrder;
}
