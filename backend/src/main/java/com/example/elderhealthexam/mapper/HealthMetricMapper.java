package com.example.elderhealthexam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.entity.HealthMetric;
import org.apache.ibatis.annotations.Mapper;

/**
 * 健康指标 Mapper。
 */
@Mapper
public interface HealthMetricMapper extends BaseMapper<HealthMetric> {
}
