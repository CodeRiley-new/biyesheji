package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.service.HealthMetricService;
import com.example.elderhealthexam.vo.HealthTrendVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 工具：查询老人健康指标趋势（仅 ELDER，复用 HealthMetricService 的可见性校验）。
 */
@Component
@RequiredArgsConstructor
public class GetHealthTrendTool implements Tool {

    private static final int MAX_POINTS = 8;

    private final HealthMetricService healthMetricService;

    @Override
    public String name() {
        return "getHealthTrend";
    }

    @Override
    public String description() {
        return "查询当前用户名下某位老人的健康指标趋势摘要。必须提供老人档案编号，可选按指标编码过滤。"
                + "只返回紧凑摘要和最近最多 8 个数据点，不做医疗诊断。";
    }

    @Override
    public String label() {
        return "正在查询健康趋势";
    }

    @Override
    public String endLabel() {
        return "已查询健康趋势";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("ELDER");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        Map<String, Object> elderlyId = new LinkedHashMap<>();
        elderlyId.put("type", "integer");
        elderlyId.put("description", "老人档案编号；不知道时先调用 listMyElderly 查询");
        properties.put("elderlyId", elderlyId);

        Map<String, Object> metricCodes = new LinkedHashMap<>();
        metricCodes.put("type", "array");
        metricCodes.put("description", "可选，指标编码数组，例如 BP_HIGH、BP_LOW、HEART_RATE、BLOOD_SUGAR、BMI、TEMPERATURE、WEIGHT、HEIGHT");
        Map<String, Object> items = new LinkedHashMap<>();
        items.put("type", "string");
        metricCodes.put("items", items);
        properties.put("metricCodes", metricCodes);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("elderlyId"));
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        ToolArgs.requireRole(context, "ELDER");
        Long elderlyId = ToolArgs.getLong(args, "elderlyId");
        if (elderlyId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请提供老人档案编号，可先调用 listMyElderly 查询");
        }
        List<String> metricCodes = ToolArgs.getStringList(args, "metricCodes");
        Set<String> filter = new java.util.HashSet<>();
        if (metricCodes != null) {
            for (String code : metricCodes) {
                if (code != null) {
                    filter.add(code.trim().toUpperCase(Locale.ROOT));
                }
            }
        }

        // Service 内部会校验当前用户是否有权查看该老人档案
        List<HealthTrendVO> trends = healthMetricService.listTrend(elderlyId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("elderlyId", elderlyId);
        if (trends == null || trends.isEmpty()) {
            result.put("empty", true);
            result.put("message", "暂无健康指标记录");
            result.put("trends", Collections.emptyList());
            return result;
        }

        List<Map<String, Object>> items = new ArrayList<>();
        for (HealthTrendVO trend : trends) {
            if (trend == null || trend.getMetricCode() == null) {
                continue;
            }
            String code = trend.getMetricCode().toUpperCase(Locale.ROOT);
            if (!filter.isEmpty() && !filter.contains(code)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("metricCode", trend.getMetricCode());
            item.put("metricName", trend.getMetricName());
            item.put("unit", trend.getUnit());
            item.put("normalRange", trend.getNormalRange());
            item.put("latestValue", trend.getLatestValue());
            item.put("latestAbnormalLevel", trend.getLatestAbnormalLevel());
            item.put("avgValue", trend.getAvgValue());
            item.put("minValue", trend.getMinValue());
            item.put("maxValue", trend.getMaxValue());
            item.put("count", trend.getCount());
            item.put("abnormalCount", trend.getAbnormalCount());
            item.put("trend", trend.getTrend());
            item.put("trendDesc", trend.getTrendDesc());

            List<Map<String, Object>> points = new ArrayList<>();
            List<HealthTrendVO.Point> sourcePoints = trend.getPoints();
            if (sourcePoints != null && !sourcePoints.isEmpty()) {
                int from = Math.max(0, sourcePoints.size() - MAX_POINTS);
                for (HealthTrendVO.Point point : sourcePoints.subList(from, sourcePoints.size())) {
                    if (point == null) {
                        continue;
                    }
                    Map<String, Object> p = new LinkedHashMap<>();
                    p.put("measuredAt", point.getMeasuredAt());
                    p.put("value", point.getValue());
                    p.put("abnormalLevel", point.getAbnormalLevel());
                    points.add(p);
                }
            }
            item.put("points", points);
            items.add(item);
        }

        result.put("empty", items.isEmpty());
        result.put("message", items.isEmpty() ? "没有符合筛选条件的健康指标记录" : "已查询健康指标趋势");
        result.put("trends", items);
        return result;
    }
}
