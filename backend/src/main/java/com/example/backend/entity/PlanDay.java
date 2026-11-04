package com.example.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 旅游计划中的某一天。
 */
@Data
@NoArgsConstructor
@TableName("plan_day")
public class PlanDay {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id; // 主键
  @TableField("plan_id")
  private Long planId; // 计划ID
  @TableField("day_number")
  private Integer dayNumber; // 第几天
  @TableField("plan_date")
  private LocalDate planDate; // 计划日期
  @TableField("description")
  private String description; // 描述
}
