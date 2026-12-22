package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

import com.example.backend.entity.ScenicSpotTag;

/**
 * 景点标签关联数据访问层。
 */
@Mapper
public interface ScenicSpotTagMapper extends BaseMapper<ScenicSpotTag> {
}
