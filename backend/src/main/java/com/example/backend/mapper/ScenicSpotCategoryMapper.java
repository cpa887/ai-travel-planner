package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

import com.example.backend.entity.ScenicSpotCategory;

/**
 * 景点分类关联数据访问层。
 */
@Mapper
public interface ScenicSpotCategoryMapper extends BaseMapper<ScenicSpotCategory> {
}
