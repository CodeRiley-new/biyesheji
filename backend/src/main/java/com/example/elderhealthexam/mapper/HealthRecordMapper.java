package com.example.elderhealthexam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.entity.HealthRecord;
import org.apache.ibatis.annotations.Mapper;

/**
 * 体检报告 Mapper。
 */
@Mapper
public interface HealthRecordMapper extends BaseMapper<HealthRecord> {
}
