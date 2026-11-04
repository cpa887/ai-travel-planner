package com.example.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.time.Instant;
import java.util.UUID;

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
  List<PlanDayRequest> days, // 天数列表
  UUID aiConversationId,  // 保存 AI 草稿时提供；普通手动创建和编辑不需要填写。
  Instant aiConversationUpdatedAt  // 用户当前看到的对话版本，防止保存时草稿已被其他页面修改。
) {

  /**
   * 保留原来的七参数构造方式，兼容已有业务代码和测试。
   */
  public TravelPlanRequest(
    String planName,
    String destination,
    LocalDate startDate,
    Integer travelDays,
    BigDecimal budget,
    String description,
    List<PlanDayRequest> days
  ) {
    this(
      planName,
      destination,
      startDate,
      travelDays,
      budget,
      description,
      days,
      null,
      null
    );
  }
}
