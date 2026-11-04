package com.example.backend.vo;

import com.example.backend.entity.PlanItem;
import com.example.backend.entity.ScenicSpot;

/**
 * 行程项目响应。
 */
public record PlanItemVO(
  Long id, // 主键
  String timePeriod, // 时间段
  Long scenicSpotId, // 景点ID
  String title, // 标题
  String note, // 备注
  Integer sortOrder, // 排序
  String scenicSpotName, // 关联景点名称，用于编辑回显
  String scenicSpotCity // 关联景点城市，用于编辑回显
) {
  public static PlanItemVO from(PlanItem item) {
    return new PlanItemVO(
      item.getId(),
      item.getTimePeriod(),
      item.getScenicSpotId(),
      item.getTitle(),
      item.getNote(),
      item.getSortOrder(),
      null,
      null
    );
  }

  public static PlanItemVO from(
    PlanItemVO item, ScenicSpot spot) {
    return new PlanItemVO(
      item.id(),
      item.timePeriod(),
      item.scenicSpotId(),
      item.title(),
      item.note(),
      item.sortOrder(),
      spot == null ? null : spot.getName(),
      spot == null ? null : spot.getCity()
    );
  }
}
