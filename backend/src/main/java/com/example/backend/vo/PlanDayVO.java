package com.example.backend.vo;

import java.time.LocalDate;
import java.util.List;

import com.example.backend.entity.PlanDay;

/**
 * 某旅行计划的某日计划响应。
 */
public record PlanDayVO(
  Long id, // 主键
  Integer dayNumber, // 第几天
  LocalDate planDate, // 计划日期
  String description, // 描述
  List<PlanItemVO> items // 行程项目
) {
  public static PlanDayVO from(PlanDay day, List<PlanItemVO> items) {
    return new PlanDayVO(
      day.getId(),
      day.getDayNumber(),
      day.getPlanDate(),
      day.getDescription(),
      items
    );
  }

  public static PlanDayVO from(PlanDayVO day, List<PlanItemVO> items) {
    return new PlanDayVO(
      day.id(),
      day.dayNumber(),
      day.planDate(),
      day.description(),
      items
    );
  }
}
