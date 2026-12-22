package com.example.elderhealthexam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统用户 Mapper。
 * <p>继承 {@link BaseMapper} 后即拥有单表 CRUD 能力，复杂 SQL 可写在
 * {@code resources/mapper/SysUserMapper.xml} 中。</p>
 */
@Mapper
public interface UserMapper extends BaseMapper<SysUser> {
}
