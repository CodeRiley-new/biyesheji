package com.example.elderhealthexam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.entity.AppointmentLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 预约状态日志 Mapper。
 */
@Mapper
public interface AppointmentLogMapper extends BaseMapper<AppointmentLog> {
}
