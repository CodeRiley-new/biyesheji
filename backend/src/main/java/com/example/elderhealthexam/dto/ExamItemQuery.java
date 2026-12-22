package com.example.elderhealthexam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 体检项目分页查询参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "体检项目查询参数")
public class ExamItemQuery extends PageQuery {

    private static final long serialVersionUID = 1L;

    @Schema(description = "项目分类")
    private String itemCategory;

    @Schema(description = "状态：1-启用，0-停用")
    private Integer status;

    @Schema(description = "是否需空腹：1-是，0-否")
    private Integer needFasting;
}
