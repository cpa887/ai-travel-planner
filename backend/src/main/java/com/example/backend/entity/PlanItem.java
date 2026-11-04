package com.example.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 某一天中的一个安排。
 */
@Data
@NoArgsConstructor
@TableName("plan_item")
public class PlanItem {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id; // 主键
  @TableField("plan_day_id")
  private Long planDayId; // 计划天ID
  // MORNING、NOON、AFTERNOON、EVENING。
  @TableField("time_period")
  private String timePeriod; // 时间段
  // 午餐、休息、交通等自定义活动可以为空。
  @TableField("scenic_spot_id")
  private Long scenicSpotId; // 景点ID
  @TableField("title")
  private String title; // 标题
  @TableField("note")
  private String note; // 备注
  @TableField("sort_order")
  private Integer sortOrder; // 排序
}
