package com.example.elderhealthexam.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 医护人员排班表 doctor_schedule。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = true)
@TableName("doctor_schedule")
@Schema(description = "医护人员排班")
public class DoctorSchedule extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 医护人员 ID（sys_user.id） */
    @Schema(description = "医护人员 ID")
    private Long doctorId;

    /** 所属社区 ID */
    @Schema(description = "所属社区 ID")
    private Long communityId;

    /** 排班日期 */
    @Schema(description = "排班日期")
    private LocalDate scheduleDate;

    /** 班次开始时间 */
    @Schema(description = "班次开始时间")
    private LocalTime startTime;

    /** 班次结束时间 */
    @Schema(description = "班次结束时间")
    private LocalTime endTime;

    /** 该班次最大可接单数 */
    @Schema(description = "该班次最大可接单数", example = "5")
    private Integer maxAppointments;

    /** 已接单数 */
    @Schema(description = "已接单数", example = "0")
    private Integer bookedCount;

    /** 状态：1-可预约，0-已满/停诊 */
    @Schema(description = "状态：1-可预约，0-已满/停诊", example = "1")
    private Integer status;

    /** 备注 */
    @Schema(description = "备注")
    private String remark;
}
