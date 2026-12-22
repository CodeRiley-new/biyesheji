package com.example.elderhealthexam.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 体检报告分页查询参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "体检报告查询参数")
public class HealthRecordQuery extends PageQuery {

    private static final long serialVersionUID = 1L;

    @Schema(description = "老人 ID")
    private Long elderlyId;

    @Schema(description = "医护人员 ID")
    private Long doctorId;

    @Schema(description = "预约单 ID")
    private Long appointmentId;

    @JsonFormat(pattern = "yyyy-MM-dd")
    @Schema(description = "出具日期起（含）")
    private LocalDate startDate;

    @JsonFormat(pattern = "yyyy-MM-dd")
    @Schema(description = "出具日期止（含）")
    private LocalDate endDate;

    @Schema(description = "数据范围（服务端自动填充）", hidden = true)
    private String scope;
}
