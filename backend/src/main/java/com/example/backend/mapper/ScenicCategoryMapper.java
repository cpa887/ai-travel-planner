package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

import com.example.backend.entity.ScenicCategory;

/**
 * 景点分类数据访问层。
 */
@Mapper
public interface ScenicCategoryMapper extends BaseMapper<ScenicCategory> {
}
