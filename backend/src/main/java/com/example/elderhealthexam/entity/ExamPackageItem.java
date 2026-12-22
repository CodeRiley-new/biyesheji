package com.example.elderhealthexam.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/**
 * 套餐-项目关联表 exam_package_item（多对多中间表）。
 *
 * <p>一条记录表示「某个套餐包含某个项目」，并记录该项目的数量、是否必做与展示顺序。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("exam_package_item")
@Schema(description = "套餐-项目关联")
public class ExamPackageItem extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 体检套餐 ID */
    @Schema(description = "体检套餐 ID")
    private Long packageId;

    /** 体检项目 ID */
    @Schema(description = "体检项目 ID")
    private Long itemId;

    /** 该项目在套餐中的数量 */
    @Schema(description = "该项目在套餐中的数量", example = "1")
    private Integer quantity;

    /** 是否必做：1-必做，0-可选 */
    @Schema(description = "是否必做：1-必做，0-可选", example = "1")
    private Integer isRequired;

    /** 套餐内展示顺序 */
    @Schema(description = "套餐内展示顺序")
    private Integer sortOrder;
}
