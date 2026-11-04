package com.example.backend.dto;

/**
 * 一天中的一个安排。
 */
public record PlanItemRequest(
  String timePeriod, // 时间段
  Long scenicSpotId, // 景点ID
  String title, // 标题
  String note, // 备注
  Integer sortOrder // 先后排序
) {
}
