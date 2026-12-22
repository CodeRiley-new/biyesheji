package com.example.elderhealthexam.assistant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.assistant.entity.AiToolCall;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 工具调用审计 Mapper。
 */
@Mapper
public interface AiToolCallMapper extends BaseMapper<AiToolCall> {
}
