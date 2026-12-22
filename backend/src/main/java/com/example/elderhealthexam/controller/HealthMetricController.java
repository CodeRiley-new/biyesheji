package com.example.elderhealthexam.controller;

import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.entity.HealthMetric;
import com.example.elderhealthexam.service.HealthMetricService;
import com.example.elderhealthexam.vo.HealthTrendVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 健康指标跟踪接口。
 *
 * <p>提供老人多次体检的指标趋势分析，是体检报告的结构化沉淀。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/health-metric")
@RequiredArgsConstructor
@Tag(name = "12-健康指标", description = "健康指标趋势分析与历史记录")
@SecurityRequirement(name = "Bearer")
public class HealthMetricController {

    private final HealthMetricService healthMetricService;

    @GetMapping("/trend/{elderlyId}")
    @Operation(summary = "查询老人的指标趋势",
            description = "按指标分组返回收缩压、舒张压、心率、血糖、BMI 等的历史数据点、"
                    + "最新值、最大最小值、平均值、异常次数与趋势判断")
    public Result<List<HealthTrendVO>> trend(@PathVariable Long elderlyId) {
        return Result.success(healthMetricService.listTrend(elderlyId));
    }

    @GetMapping("/history/{elderlyId}")
    @Operation(summary = "查询老人的指标历史明细")
    public Result<List<HealthMetric>> history(
            @PathVariable Long elderlyId,
            @Parameter(description = "指标编码，不传返回全部")
            @RequestParam(required = false) String metricCode) {
        return Result.success(healthMetricService.listHistory(elderlyId, metricCode));
    }

    @GetMapping("/by-record/{recordId}")
    @Operation(summary = "查询某次体检报告产生的指标")
    public Result<List<HealthMetric>> byRecord(@PathVariable Long recordId) {
        return Result.success(healthMetricService.listByRecord(recordId));
    }
}
