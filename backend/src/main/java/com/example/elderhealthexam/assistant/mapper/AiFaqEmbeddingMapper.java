package com.example.elderhealthexam.assistant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.assistant.entity.AiFaqEmbedding;
import org.apache.ibatis.annotations.Mapper;

/**
 * FAQ 向量 Mapper。
 */
@Mapper
public interface AiFaqEmbeddingMapper extends BaseMapper<AiFaqEmbedding> {
}
