package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.backend.entity.ScenicSpotCategory;
import org.apache.ibatis.annotations.Mapper;

/**
 * 景点分类关联数据访问层。
 */
@Mapper
public interface ScenicSpotCategoryMapper extends BaseMapper<ScenicSpotCategory> {
}
