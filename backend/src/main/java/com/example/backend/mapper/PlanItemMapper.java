package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

import com.example.backend.entity.PlanItem;

/**
 * 行程项目数据库访问接口。
 */
@Mapper
public interface PlanItemMapper extends BaseMapper<PlanItem> {
}
