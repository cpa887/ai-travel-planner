package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.backend.entity.ScenicSpotTag;
import org.apache.ibatis.annotations.Mapper;

/**
 * 景点标签关联数据访问层。
 */
@Mapper
public interface ScenicSpotTagMapper extends BaseMapper<ScenicSpotTag> {
}
