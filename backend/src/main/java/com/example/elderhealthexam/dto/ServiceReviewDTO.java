package com.example.elderhealthexam.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 服务评价提交参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "服务评价参数")
public class ServiceReviewDTO extends PageQuery {

    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID（回复时不需要传）")
    private Long id;

    @NotNull(message = "预约单 ID 不能为空")
    @Schema(description = "关联预约单 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long appointmentId;

    @NotNull(message = "综合评分不能为空")
    @Min(value = 1, message = "评分为1-5")
    @Max(value = 5, message = "评分为1-5")
    @Schema(description = "综合评分 1-5", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer overallScore;

    @Min(value = 1, message = "评分为1-5")
    @Max(value = 5, message = "评分为1-5")
    @Schema(description = "服务态度评分 1-5", example = "5")
    private Integer attitudeScore;

    @Min(value = 1, message = "评分为1-5")
    @Max(value = 5, message = "评分为1-5")
    @Schema(description = "专业水平评分 1-5", example = "5")
    private Integer professionalScore;

    @Min(value = 1, message = "评分为1-5")
    @Max(value = 5, message = "评分为1-5")
    @Schema(description = "准时程度评分 1-5", example = "4")
    private Integer punctualityScore;

    @Size(max = 1000, message = "评价内容不能超过 1000 位")
    @Schema(description = "评价内容")
    private String content;

    @Min(value = 0, message = "取值 0 或 1")
    @Max(value = 1, message = "取值 0 或 1")
    @Schema(description = "是否匿名：1-是，0-否", example = "0")
    private Integer isAnonymous;

    @Size(max = 1000, message = "回复内容不能超过 1000 位")
    @Schema(description = "回复内容（管理员/医生回复时使用）")
    private String replyContent;
}
