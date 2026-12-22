package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

import com.example.backend.entity.AppUser;

/**
 * 用户数据访问接口。
 */
@Mapper
public interface AppUserMapper extends BaseMapper<AppUser> {
}
