package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.backend.entity.PlanItem;
import org.apache.ibatis.annotations.Mapper;

/**
 * 行程项目数据库访问接口。
 */
@Mapper
public interface PlanItemMapper extends BaseMapper<PlanItem> {
}
