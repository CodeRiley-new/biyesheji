package com.example.elderhealthexam.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 预约单分页查询参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "预约单查询参数")
public class AppointmentQuery extends PageQuery {

    private static final long serialVersionUID = 1L;

    @Schema(description = "预约状态：0-待派单，1-已派单，2-已接单，3-体检中，4-已完成，5-已取消")
    private Integer status;

    @Schema(description = "老人 ID")
    private Long elderlyId;

    @Schema(description = "医护人员 ID")
    private Long doctorId;

    @Schema(description = "体检套餐 ID")
    private Long packageId;

    @Schema(description = "下单人 ID")
    private Long familyId;

    @JsonFormat(pattern = "yyyy-MM-dd")
    @Schema(description = "上门日期起（含）", example = "2025-06-01")
    private LocalDate startDate;

    @JsonFormat(pattern = "yyyy-MM-dd")
    @Schema(description = "上门日期止（含）", example = "2025-06-30")
    private LocalDate endDate;

    /**
     * 数据范围控制（由服务层根据当前登录用户自动设置，前端无需传）。
     * <ul>
     *   <li>{@code self}  —— 只能看自己名下老人的预约（老人/家属）</li>
     *   <li>{@code doctor} —— 只能看派给自己的预约（医护人员）</li>
     *   <li>管理员不限制</li>
     * </ul>
     */
    @Schema(description = "数据范围（服务端自动填充，前端无需传）", hidden = true)
    private String scope;
}
