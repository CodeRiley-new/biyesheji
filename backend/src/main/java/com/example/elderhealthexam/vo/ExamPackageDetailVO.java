package com.example.elderhealthexam.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 体检套餐详情（含项目清单）。
 *
 * <p>相比直接返回 {@code exam_package} 实体，这里额外携带：
 * 结构化的项目列表、项目数量统计、按项目累加的计算价格，
 * 便于前端展示与核对「套餐价 vs 单项累加价」。</p>
 */
@Data
@Schema(description = "体检套餐详情")
public class ExamPackageDetailVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID")
    private Long id;

    @Schema(description = "套餐名称")
    private String packageName;

    @Schema(description = "套餐编码")
    private String packageCode;

    @Schema(description = "套餐说明")
    private String description;

    @Schema(description = "兼容字段：项目名拼接文本（已由项目清单取代）")
    private String items;

    @Schema(description = "套餐价格（元）")
    private BigDecimal price;

    @Schema(description = "预计耗时（分钟）")
    private Integer duration;

    @Schema(description = "适用人群")
    private String targetCrowd;

    @Schema(description = "状态：1-启用，0-停用")
    private Integer status;

    @Schema(description = "包含的项目数量")
    private Integer itemCount;

    @Schema(description = "按单项价格累加的总价")
    private BigDecimal itemsTotalPrice;

    @Schema(description = "包含的体检项目清单")
    private List<PackageItemVO> itemList;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
