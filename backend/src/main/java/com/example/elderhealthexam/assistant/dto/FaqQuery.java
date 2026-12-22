package com.example.elderhealthexam.assistant.dto;

import com.example.elderhealthexam.dto.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * FAQ 分页查询参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "FAQ 查询参数")
public class FaqQuery extends PageQuery {

    private static final long serialVersionUID = 1L;

    @Schema(description = "分类")
    private String category;

    @Schema(description = "是否启用：1-启用，0-停用")
    private Integer enabled;
}
