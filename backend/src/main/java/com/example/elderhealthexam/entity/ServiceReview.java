package com.example.elderhealthexam.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 服务评价表 service_review。
 *
 * <p>老人/家属对已完成的上门体检服务进行评分与评价，管理员或医生可回复。
 * 该表支撑「医生好评率」等统计，形成服务质量闭环。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("service_review")
@Schema(description = "服务评价")
public class ServiceReview extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 关联预约单 ID（一单一评） */
    @Schema(description = "关联预约单 ID")
    private Long appointmentId;

    /** 预约单号（冗余） */
    @Schema(description = "预约单号")
    private String appointmentNo;

    /** 老人 ID */
    @Schema(description = "老人 ID")
    private Long elderlyId;

    /** 被评价的医护人员 ID */
    @Schema(description = "被评价的医护人员 ID")
    private Long doctorId;

    /** 评价人 ID */
    @Schema(description = "评价人 ID")
    private Long reviewerId;

    /** 评价人姓名（冗余） */
    @Schema(description = "评价人姓名")
    private String reviewerName;

    /** 综合评分 1-5 */
    @Schema(description = "综合评分 1-5", example = "5")
    private Integer overallScore;

    /** 服务态度评分 1-5 */
    @Schema(description = "服务态度评分 1-5", example = "5")
    private Integer attitudeScore;

    /** 专业水平评分 1-5 */
    @Schema(description = "专业水平评分 1-5", example = "5")
    private Integer professionalScore;

    /** 准时程度评分 1-5 */
    @Schema(description = "准时程度评分 1-5", example = "4")
    private Integer punctualityScore;

    /** 评价内容 */
    @Schema(description = "评价内容")
    private String content;

    /** 是否匿名：1-是，0-否 */
    @Schema(description = "是否匿名：1-是，0-否", example = "0")
    private Integer isAnonymous;

    /** 回复内容 */
    @Schema(description = "回复内容")
    private String replyContent;

    /** 回复时间 */
    @Schema(description = "回复时间")
    private LocalDateTime replyTime;

    /** 回复人 ID */
    @Schema(description = "回复人 ID")
    private Long replyBy;
}
