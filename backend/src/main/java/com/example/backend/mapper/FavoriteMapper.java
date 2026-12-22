package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

import com.example.backend.entity.Favorite;

/**
 * 景点收藏数据访问接口。
 */
@Mapper
public interface FavoriteMapper extends BaseMapper<Favorite> {
}
