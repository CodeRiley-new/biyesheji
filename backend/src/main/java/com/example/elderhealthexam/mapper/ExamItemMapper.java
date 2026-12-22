package com.example.elderhealthexam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.entity.ExamItem;
import org.apache.ibatis.annotations.Mapper;

/**
 * 体检项目 Mapper。
 */
@Mapper
public interface ExamItemMapper extends BaseMapper<ExamItem> {
}
