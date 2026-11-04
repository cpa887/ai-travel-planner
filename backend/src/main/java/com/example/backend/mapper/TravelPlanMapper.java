package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.backend.entity.TravelPlan;
import org.apache.ibatis.annotations.Mapper;

/**
 * 旅游计划数据库访问接口。
 */
@Mapper
public interface TravelPlanMapper extends BaseMapper<TravelPlan> {
}
