package com.example.elderhealthexam.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 排班返回体（含医护人员信息）。
 */
@Data
@Schema(description = "排班详情")
public class DoctorScheduleVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID")
    private Long id;

    @Schema(description = "医护人员 ID")
    private Long doctorId;

    @Schema(description = "医护人员姓名")
    private String doctorName;

    @Schema(description = "医护人员电话")
    private String doctorPhone;

    @Schema(description = "所属社区 ID")
    private Long communityId;

    @Schema(description = "排班日期")
    private LocalDate scheduleDate;

    @Schema(description = "班次开始时间")
    private LocalTime startTime;

    @Schema(description = "班次结束时间")
    private LocalTime endTime;

    @Schema(description = "最大可接单数")
    private Integer maxAppointments;

    @Schema(description = "已接单数")
    private Integer bookedCount;

    @Schema(description = "剩余可接单数")
    private Integer remaining;

    @Schema(description = "状态：1-可预约，0-已满/停诊")
    private Integer status;

    @Schema(description = "状态文本")
    private String statusLabel;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
