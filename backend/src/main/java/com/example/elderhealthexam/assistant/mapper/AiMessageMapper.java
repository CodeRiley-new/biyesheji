package com.example.elderhealthexam.assistant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.assistant.entity.AiMessage;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 会话消息 Mapper。
 */
@Mapper
public interface AiMessageMapper extends BaseMapper<AiMessage> {
}
