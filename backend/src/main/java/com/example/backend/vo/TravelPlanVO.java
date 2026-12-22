package com.example.backend.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.example.backend.entity.TravelPlan;

/**
 * 旅游计划详情响应。
 */
public record TravelPlanVO(
  Long id, // 主键
  String planName, // 计划名称
  String destination, // 目的地
  LocalDate startDate, // 开始日期
  Integer travelDays, // 旅行天数
  BigDecimal budget, // 预算
  String description, // 描述
  LocalDateTime createdAt, // 创建时间
  LocalDateTime updatedAt, // 更新时间
  List<PlanDayVO> days // 计划天数
) {
  public static TravelPlanVO from(TravelPlan plan, List<PlanDayVO> days) {
    return new TravelPlanVO(
      plan.getId(),
      plan.getPlanName(),
      plan.getDestination(),
      plan.getStartDate(),
      plan.getTravelDays(),
      plan.getBudget(),
      plan.getDescription(),
      plan.getCreatedAt(),
      plan.getUpdatedAt(),
      days
    );
  }
}
