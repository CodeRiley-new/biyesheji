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
 * 预约单表 appointment —— 系统核心业务表。
 *
 * <p>状态流转（{@link Status}）：
 * 待派单 → 已派单 → 已接单 → 体检中 → 已完成 / 已取消</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("appointment")
@Schema(description = "体检预约单")
public class Appointment extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 预约单号 */
    @Schema(description = "预约单号", example = "APT202501010001")
    private String appointmentNo;

    /** 老人 ID（elderly.id） */
    @Schema(description = "老人 ID")
    private Long elderlyId;

    /** 下单人 ID（sys_user.id），可能是老人本人或家属 */
    @Schema(description = "下单人 ID")
    private Long familyId;

    /** 体检套餐 ID */
    @Schema(description = "体检套餐 ID")
    private Long packageId;

    /** 派单的医护人员 ID（sys_user.id），未派单时为空 */
    @Schema(description = "派单的医护人员 ID")
    private Long doctorId;

    /** 上门体检时间 */
    @Schema(description = "上门体检时间")
    private LocalDateTime appointmentTime;

    /** 上门地址 */
    @Schema(description = "上门地址")
    private String address;

    /** 联系人姓名 */
    @Schema(description = "联系人姓名")
    private String contactName;

    /** 联系人电话 */
    @Schema(description = "联系人电话")
    private String contactPhone;

    /** 预约状态：0-待派单，1-已派单，2-已接单，3-体检中，4-已完成，5-已取消 */
    @Schema(description = "预约状态", example = "0",
            allowableValues = {"0", "1", "2", "3", "4", "5"})
    private Integer status;

    /** 用户备注 */
    @Schema(description = "用户备注")
    private String remark;

    /** 取消原因 */
    @Schema(description = "取消原因")
    private String cancelReason;

    /** 派单时间 */
    @Schema(description = "派单时间")
    private LocalDateTime dispatchTime;

    /** 完成时间 */
    @Schema(description = "完成时间")
    private LocalDateTime finishTime;

    /**
     * 预约状态常量与说明。
     */
    @Schema(description = "预约状态枚举")
    public enum Status {

        /** 待派单：用户已提交，等待社区管理员分配医护人员 */
        PENDING_DISPATCH(0, "待派单"),
        /** 已派单：管理员已指定医护人员 */
        DISPATCHED(1, "已派单"),
        /** 已接单：医护人员确认接单 */
        ACCEPTED(2, "已接单"),
        /** 体检中：医护人员已上门，正在采集数据 */
        EXAMINING(3, "体检中"),
        /** 已完成：体检报告已上传 */
        FINISHED(4, "已完成"),
        /** 已取消 */
        CANCELLED(5, "已取消");

        private final Integer code;
        private final String desc;

        Status(Integer code, String desc) {
            this.code = code;
            this.desc = desc;
        }

        public Integer getCode() {
            return code;
        }

        public String getDesc() {
            return desc;
        }
    }
}
