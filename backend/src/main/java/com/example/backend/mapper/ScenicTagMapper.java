package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

import com.example.backend.entity.ScenicTag;

/**
 * 景点标签数据访问层。
 */
@Mapper
public interface ScenicTagMapper extends BaseMapper<ScenicTag> {
}
