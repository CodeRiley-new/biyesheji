package com.example.elderhealthexam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.entity.DoctorSchedule;
import org.apache.ibatis.annotations.Mapper;

/**
 * 医护人员排班 Mapper。
 */
@Mapper
public interface DoctorScheduleMapper extends BaseMapper<DoctorSchedule> {
}
