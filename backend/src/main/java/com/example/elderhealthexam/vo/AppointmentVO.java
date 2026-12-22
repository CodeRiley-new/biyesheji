package com.example.elderhealthexam.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 预约单返回体。
 * <p>把关联表的外键翻译成名称，避免前端为一行数据发多次请求。</p>
 */
@Data
@Schema(description = "预约单详情")
public class AppointmentVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID")
    private Long id;

    @Schema(description = "预约单号")
    private String appointmentNo;

    // ==================== 关联信息 ====================

    @Schema(description = "老人 ID")
    private Long elderlyId;

    @Schema(description = "老人姓名")
    private String elderlyName;

    @Schema(description = "老人性别：1-男，2-女")
    private Integer elderlyGender;

    @Schema(description = "老人联系电话")
    private String elderlyPhone;

    @Schema(description = "下单人 ID")
    private Long familyId;

    @Schema(description = "下单人姓名")
    private String familyName;

    @Schema(description = "体检套餐 ID")
    private Long packageId;

    @Schema(description = "体检套餐名称")
    private String packageName;

    @Schema(description = "医护人员 ID")
    private Long doctorId;

    @Schema(description = "医护人员姓名")
    private String doctorName;

    @Schema(description = "医护人员电话")
    private String doctorPhone;

    // ==================== 预约内容 ====================

    @Schema(description = "上门体检时间")
    private LocalDateTime appointmentTime;

    @Schema(description = "上门地址")
    private String address;

    @Schema(description = "联系人姓名")
    private String contactName;

    @Schema(description = "联系人电话")
    private String contactPhone;

    @Schema(description = "预约状态：0-待派单，1-已派单，2-已接单，3-体检中，4-已完成，5-已取消")
    private Integer status;

    @Schema(description = "状态文本")
    private String statusLabel;

    @Schema(description = "用户备注")
    private String remark;

    @Schema(description = "取消原因")
    private String cancelReason;

    @Schema(description = "派单时间")
    private LocalDateTime dispatchTime;

    @Schema(description = "完成时间")
    private LocalDateTime finishTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "是否已有体检报告")
    private Boolean hasReport;
}
