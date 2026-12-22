package com.example.elderhealthexam.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 排班分页查询参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "排班查询参数")
public class DoctorScheduleQuery extends PageQuery {

    private static final long serialVersionUID = 1L;

    @Schema(description = "医护人员 ID")
    private Long doctorId;

    @Schema(description = "所属社区 ID")
    private Long communityId;

    @JsonFormat(pattern = "yyyy-MM-dd")
    @Schema(description = "排班日期起（含）")
    private LocalDate startDate;

    @JsonFormat(pattern = "yyyy-MM-dd")
    @Schema(description = "排班日期止（含）")
    private LocalDate endDate;

    @Schema(description = "状态：1-可预约，0-已满/停诊")
    private Integer status;
}
