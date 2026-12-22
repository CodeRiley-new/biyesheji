package com.example.elderhealthexam.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 服务评价返回体（含关联信息与脱敏处理）。
 */
@Data
@Schema(description = "服务评价详情")
public class ServiceReviewVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID")
    private Long id;

    @Schema(description = "关联预约单 ID")
    private Long appointmentId;

    @Schema(description = "预约单号")
    private String appointmentNo;

    @Schema(description = "老人 ID")
    private Long elderlyId;

    @Schema(description = "老人姓名")
    private String elderlyName;

    @Schema(description = "被评价医护人员 ID")
    private Long doctorId;

    @Schema(description = "被评价医护人员姓名")
    private String doctorName;

    @Schema(description = "评价人姓名（匿名时为「匿名用户」）")
    private String reviewerName;

    @Schema(description = "综合评分 1-5")
    private Integer overallScore;

    @Schema(description = "服务态度评分 1-5")
    private Integer attitudeScore;

    @Schema(description = "专业水平评分 1-5")
    private Integer professionalScore;

    @Schema(description = "准时程度评分 1-5")
    private Integer punctualityScore;

    @Schema(description = "评分文本，如「非常满意」")
    private String scoreLabel;

    @Schema(description = "评价内容")
    private String content;

    @Schema(description = "是否匿名：1-是，0-否")
    private Integer isAnonymous;

    @Schema(description = "回复内容")
    private String replyContent;

    @Schema(description = "回复时间")
    private LocalDateTime replyTime;

    @Schema(description = "评价时间")
    private LocalDateTime createTime;
}
