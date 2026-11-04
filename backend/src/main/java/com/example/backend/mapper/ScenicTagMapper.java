package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.backend.entity.ScenicTag;
import org.apache.ibatis.annotations.Mapper;

/**
 * 景点标签数据访问层。
 */
@Mapper
public interface ScenicTagMapper extends BaseMapper<ScenicTag> {
}
