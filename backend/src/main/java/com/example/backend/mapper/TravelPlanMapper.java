package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

import com.example.backend.entity.TravelPlan;

/**
 * 旅游计划数据库访问接口。
 */
@Mapper
public interface TravelPlanMapper extends BaseMapper<TravelPlan> {
}
