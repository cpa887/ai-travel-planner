package com.example.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 景点分类实体。
 * 对应数据库表：scenic_category
 */
@Data
@TableName("scenic_category")
public class ScenicCategory {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id; // 分类主键。
  @TableField("name")
  private String name; // 分类名称
  @TableField("description")
  private String description; // 分类描述。
  @TableField("created_at")
  private LocalDateTime createdAt; // 创建时间。
  @TableField("updated_at")
  private LocalDateTime updatedAt; // 修改时间。
}
