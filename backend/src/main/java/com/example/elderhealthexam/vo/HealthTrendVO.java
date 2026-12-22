package com.example.elderhealthexam.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 健康指标趋势。
 *
 * <p>按「指标」维度聚合某位老人的历史测量值，前端据此绘制趋势折线图，
 * 并展示最新值、最大/最小值与异常次数。</p>
 */
@Data
@Schema(description = "健康指标趋势")
public class HealthTrendVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "指标编码", example = "BP_HIGH")
    private String metricCode;

    @Schema(description = "指标名称", example = "收缩压")
    private String metricName;

    @Schema(description = "单位", example = "mmHg")
    private String unit;

    @Schema(description = "参考范围")
    private String normalRange;

    @Schema(description = "测量次数")
    private Integer count;

    @Schema(description = "最新值")
    private BigDecimal latestValue;

    @Schema(description = "最新值的异常等级：0-正常，1-偏高，2-偏高较多，3-偏低")
    private Integer latestAbnormalLevel;

    @Schema(description = "历史最大值")
    private BigDecimal maxValue;

    @Schema(description = "历史最小值")
    private BigDecimal minValue;

    @Schema(description = "平均值")
    private BigDecimal avgValue;

    @Schema(description = "异常次数（abnormalLevel > 0 的记录数）")
    private Integer abnormalCount;

    @Schema(description = "趋势判断：up-上升，down-下降，stable-平稳")
    private String trend;

    @Schema(description = "趋势描述文本")
    private String trendDesc;

    @Schema(description = "数据点列表（按测量时间升序）")
    private List<Point> points;

    /**
     * 单个数据点。
     */
    @Data
    @Schema(description = "趋势数据点")
    public static class Point implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        @Schema(description = "测量时间")
        private String measuredAt;

        @Schema(description = "指标值")
        private BigDecimal value;

        @Schema(description = "异常等级")
        private Integer abnormalLevel;
    }
}
