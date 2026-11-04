package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.backend.entity.ScenicCategory;
import org.apache.ibatis.annotations.Mapper;

/**
 * 景点分类数据访问层。
 */
@Mapper
public interface ScenicCategoryMapper extends BaseMapper<ScenicCategory> {
}
