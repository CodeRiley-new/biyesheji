package com.example.elderhealthexam.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 医护人员排班新增 / 修改参数。
 */
@Data
@Schema(description = "排班参数")
public class DoctorScheduleDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键 ID（修改时必填）")
    private Long id;

    @NotNull(message = "医护人员不能为空")
    @Schema(description = "医护人员 ID（sys_user.id）", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long doctorId;

    @Schema(description = "所属社区 ID")
    private Long communityId;

    @NotNull(message = "排班日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    @Schema(description = "排班日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2025-06-01")
    private LocalDate scheduleDate;

    @NotNull(message = "班次开始时间不能为空")
    @JsonFormat(pattern = "HH:mm:ss")
    @Schema(description = "班次开始时间", requiredMode = Schema.RequiredMode.REQUIRED, example = "08:30:00")
    private LocalTime startTime;

    @NotNull(message = "班次结束时间不能为空")
    @JsonFormat(pattern = "HH:mm:ss")
    @Schema(description = "班次结束时间", requiredMode = Schema.RequiredMode.REQUIRED, example = "12:00:00")
    private LocalTime endTime;

    @Min(value = 1, message = "最大接单数至少为 1")
    @Schema(description = "该班次最大可接单数", example = "5")
    private Integer maxAppointments;

    @Schema(description = "状态：1-可预约，0-已满/停诊", example = "1")
    private Integer status;

    @Schema(description = "备注")
    private String remark;
}
