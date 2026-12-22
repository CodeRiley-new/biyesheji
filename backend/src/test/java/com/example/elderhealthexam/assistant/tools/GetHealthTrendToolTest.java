package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.service.HealthMetricService;
import com.example.elderhealthexam.vo.HealthTrendVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * getHealthTrend 工具测试。
 */
class GetHealthTrendToolTest {

    private HealthMetricService healthMetricService;
    private GetHealthTrendTool tool;
    private ToolContext context;

    @BeforeEach
    void setUp() {
        healthMetricService = mock(HealthMetricService.class);
        tool = new GetHealthTrendTool(healthMetricService);
        context = new ToolContext();
        context.setUserId(4L);
        context.setRole("ELDER");
    }

    private HealthTrendVO trend(String code, String name, int pointCount) {
        HealthTrendVO vo = new HealthTrendVO();
        vo.setMetricCode(code);
        vo.setMetricName(name);
        vo.setUnit("mmHg");
        vo.setNormalRange("90-139");
        vo.setLatestValue(new BigDecimal("145"));
        vo.setLatestAbnormalLevel(1);
        vo.setAvgValue(new BigDecimal("140"));
        vo.setMinValue(new BigDecimal("130"));
        vo.setMaxValue(new BigDecimal("150"));
        vo.setCount(pointCount);
        vo.setAbnormalCount(2);
        vo.setTrend("up");
        vo.setTrendDesc("较此前平均上升 3.0%");
        List<HealthTrendVO.Point> points = new ArrayList<>();
        for (int i = 1; i <= pointCount; i++) {
            HealthTrendVO.Point p = new HealthTrendVO.Point();
            p.setMeasuredAt("p" + i);
            p.setValue(BigDecimal.valueOf(130 + i));
            p.setAbnormalLevel(i % 2);
            points.add(p);
        }
        vo.setPoints(points);
        return vo;
    }

    private Map<String, Object> args() {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("elderlyId", 1L);
        return args;
    }

    @Test
    @DisplayName("按 metricCodes 过滤并最多返回最近 8 个数据点")
    void shouldFilterAndLimitPoints() {
        when(healthMetricService.listTrend(1L))
                .thenReturn(List.of(trend("BP_HIGH", "收缩压", 12), trend("BP_LOW", "舒张压", 3)));
        Map<String, Object> args = args();
        args.put("metricCodes", List.of("BP_HIGH"));

        Object result = tool.execute(context, args);
        Map<?, ?> map = (Map<?, ?>) result;
        assertEquals(false, map.get("empty"));
        List<?> trends = (List<?>) map.get("trends");
        assertEquals(1, trends.size());
        Map<?, ?> item = (Map<?, ?>) trends.get(0);
        assertEquals("BP_HIGH", item.get("metricCode"));
        List<?> points = (List<?>) item.get("points");
        assertEquals(8, points.size());
        assertEquals("p5", ((Map<?, ?>) points.get(0)).get("measuredAt"));
        assertEquals("p12", ((Map<?, ?>) points.get(7)).get("measuredAt"));
    }

    @Test
    @DisplayName("无记录时返回明确的空结果提示")
    void shouldReturnEmptyMessage() {
        when(healthMetricService.listTrend(1L)).thenReturn(List.of());
        Object result = tool.execute(context, args());
        Map<?, ?> map = (Map<?, ?>) result;
        assertEquals(true, map.get("empty"));
        assertTrue(String.valueOf(map.get("message")).contains("暂无健康指标记录"));
    }

    @Test
    @DisplayName("他人老人档案被 Service 拒绝")
    void shouldPropagateForbiddenFromService() {
        when(healthMetricService.listTrend(eq(1L)))
                .thenThrow(new BusinessException(ResultCode.FORBIDDEN, "无权查看该老人的健康指标"));
        BusinessException ex = assertThrows(BusinessException.class, () -> tool.execute(context, args()));
        assertTrue(ex.getMessage().contains("无权"));
    }
}
