package com.example.elderhealthexam.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 首页统计看板返回体。
 */
@Data
@Schema(description = "统计看板数据")
public class DashboardVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "在册老人总数")
    private Long elderlyTotal;

    @Schema(description = "启用中的体检套餐数")
    private Long packageTotal;

    @Schema(description = "医护人员总数")
    private Long doctorTotal;

    @Schema(description = "预约单总数")
    private Long appointmentTotal;

    @Schema(description = "待派单数量")
    private Long pendingDispatchCount;

    @Schema(description = "进行中数量（已派单+已接单+体检中）")
    private Long processingCount;

    @Schema(description = "本月已完成数量")
    private Long monthFinishedCount;

    @Schema(description = "已取消数量")
    private Long cancelledCount;

    @Schema(description = "各状态数量分布：key 为状态码，value 为数量")
    private Map<Integer, Long> statusDistribution;

    @Schema(description = "近 7 天每日预约量：key 为日期(yyyy-MM-dd)，value 为数量")
    private Map<String, Long> recentDailyCount;

    @Schema(description = "最近预约列表")
    private List<AppointmentVO> recentAppointments;
}
