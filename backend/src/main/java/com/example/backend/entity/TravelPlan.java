package com.example.backend.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户旅游计划主表。
 */
@Data
@NoArgsConstructor
@TableName("travel_plan")
public class TravelPlan {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id; // 主键
  @TableField("user_id")
  private Long userId; // 用户ID
  @TableField("plan_name")
  private String planName; // 计划名称
  @TableField("destination")
  private String destination; // 目的地
  @TableField("start_date")
  private LocalDate startDate; // 开始日期
  @TableField("travel_days")
  private Integer travelDays; // 旅行天数
  @TableField("budget")
  private BigDecimal budget; // 预算
  @TableField("description")
  private String description; // 描述
  @TableField("created_at")
  private LocalDateTime createdAt; // 创建时间
  @TableField("updated_at")
  private LocalDateTime updatedAt; // 更新时间
}
