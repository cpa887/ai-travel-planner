package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

import com.example.backend.entity.PlanDay;

/**
 * 计划日期数据库访问接口。
 */
@Mapper
public interface PlanDayMapper extends BaseMapper<PlanDay> {
}
