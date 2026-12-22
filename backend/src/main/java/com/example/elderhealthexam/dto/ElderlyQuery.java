package com.example.elderhealthexam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 老人档案分页查询参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "老人档案查询参数")
public class ElderlyQuery extends PageQuery {

    private static final long serialVersionUID = 1L;

    @Schema(description = "姓名（模糊匹配）")
    private String name;

    @Schema(description = "联系电话（模糊匹配）")
    private String phone;

    @Schema(description = "所属社区 ID")
    private Long communityId;

    @Min(value = 1, message = "行动能力取值 1-3")
    @Max(value = 3, message = "行动能力取值 1-3")
    @Schema(description = "行动能力：1-自理，2-半失能，3-失能")
    private Integer mobility;
}
