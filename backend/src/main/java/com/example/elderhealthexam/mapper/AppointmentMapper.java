package com.example.elderhealthexam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.entity.Appointment;
import org.apache.ibatis.annotations.Mapper;

/**
 * 预约单 Mapper。
 */
@Mapper
public interface AppointmentMapper extends BaseMapper<Appointment> {
}
