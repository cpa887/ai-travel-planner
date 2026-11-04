package com.example.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * 从对话中识别出的旅游需求。
 * 允许字段暂时缺失，信息完整后才能生成行程。
 */
public record AiTravelRequirements(
  @Size(max = 100)
  String destination,  // 目的地城市，用于筛选站内候选景点。

  @Min(1)
  @Max(7)
  Integer travelDays,  // 旅行天数；生成结果的每日安排数量需要与它一致。

  @DecimalMin("0")
  @Digits(integer = 10, fraction = 2)
  BigDecimal budget,  // 所有人整趟旅行的人民币总预算；null 表示尚未提供。

  @Min(1)
  @Max(20)
  Integer travelerCount,  // 出行人数，用于模型理解同行规模和总预算。

  @Size(max = 10)
  List<@NotBlank @Size(max = 100) String> preferences  // null 表示尚未询问或识别；空列表表示用户明确没有特别偏好。
) {
}
