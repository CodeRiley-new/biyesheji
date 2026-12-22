package com.example.elderhealthexam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 服务评价分页查询参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "服务评价查询参数")
public class ServiceReviewQuery extends PageQuery {

    private static final long serialVersionUID = 1L;

    @Schema(description = "被评价医护人员 ID")
    private Long doctorId;

    @Schema(description = "老人 ID")
    private Long elderlyId;

    @Schema(description = "综合评分")
    private Integer overallScore;

    @Schema(description = "最低评分（用于筛选差评，如 1-2 分）")
    private Integer minScore;

    @Schema(description = "是否有回复：1-已回复，0-未回复")
    private Integer hasReply;
}
