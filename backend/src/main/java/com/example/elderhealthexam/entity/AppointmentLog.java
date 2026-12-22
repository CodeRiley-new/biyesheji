package com.example.elderhealthexam.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/**
 * 预约状态日志表 appointment_log。
 *
 * <p>预约单每次状态流转都会写入一条日志，形成完整的、可回溯的操作轨迹。
 * 与直接在 {@code appointment} 表上覆盖状态相比，日志能回答
 * 「谁在什么时候把状态从 X 改成了 Y、为什么」，是审计与纠纷追溯的基础。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("appointment_log")
@Schema(description = "预约状态日志")
public class AppointmentLog extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 预约单 ID */
    @Schema(description = "预约单 ID")
    private Long appointmentId;

    /** 预约单号（冗余，便于列表展示） */
    @Schema(description = "预约单号")
    private String appointmentNo;

    /** 变更前状态 */
    @Schema(description = "变更前状态")
    private Integer fromStatus;

    /** 变更后状态 */
    @Schema(description = "变更后状态")
    private Integer toStatus;

    /** 操作名称 */
    @Schema(description = "操作名称", example = "派单")
    private String action;

    /** 操作人 ID */
    @Schema(description = "操作人 ID")
    private Long operatorId;

    /** 操作人姓名（冗余） */
    @Schema(description = "操作人姓名")
    private String operatorName;

    /** 操作人角色 */
    @Schema(description = "操作人角色")
    private String operatorRole;

    /** 备注 */
    @Schema(description = "备注，如取消原因、改派说明")
    private String remark;
}
