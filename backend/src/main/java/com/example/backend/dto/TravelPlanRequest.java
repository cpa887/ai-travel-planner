package com.example.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 创建或修改旅游计划的完整请求。
 */
public record TravelPlanRequest(
  String planName, // 计划名称
  String destination, // 目的地
  LocalDate startDate, // 开始日期
  Integer travelDays, // 旅行天数
  BigDecimal budget, // 预算
  String description, // 描述
  List<PlanDayRequest> days // 每日行程列表
) {
}
