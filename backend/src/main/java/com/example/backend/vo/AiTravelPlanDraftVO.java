package com.example.backend.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 返回给前端的 AI 行程草稿。
 * 尚未保存，因此没有计划 ID、创建时间等数据库字段。
 */
public record AiTravelPlanDraftVO(
  String planName,       // 模型生成的标题，用户可以修改。
  String destination,    // 使用用户提交的目的地。
  LocalDate startDate,   // 生成时为空，用户可以在编辑时选择日期。
  Integer travelDays,    // 使用用户提交的出行天数。
  BigDecimal budget,     // 所有人整趟旅行的总预算。
  String description,   // 模型生成的计划说明。
  List<PlanDayVO> days   // 每日安排和行程项目结构。
) {
}
