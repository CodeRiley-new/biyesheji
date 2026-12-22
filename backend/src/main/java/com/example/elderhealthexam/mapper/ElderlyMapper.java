package com.example.elderhealthexam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.entity.Elderly;
import org.apache.ibatis.annotations.Mapper;

/**
 * 老人档案 Mapper。
 */
@Mapper
public interface ElderlyMapper extends BaseMapper<Elderly> {
}
