package com.example.backend.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 计划中的某一天。
 */
public record PlanDayRequest(
  Integer dayNumber, // 第几天
  LocalDate planDate, // 计划日期
  String description, // 描述
  List<PlanItemRequest> items // 安排列表
) {
}
