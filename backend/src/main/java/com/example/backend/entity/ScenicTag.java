package com.example.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 景点标签实体。
 * 对应数据库表：scenic_tag
 */
@Data
@TableName("scenic_tag")
public class ScenicTag {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id; // 标签主键。
  @TableField("name")
  private String name; // 标签名称。
  @TableField("description")
  private String description; // 标签描述。
  @TableField("created_at")
  private LocalDateTime createdAt; // 创建时间。
  @TableField("updated_at")
  private LocalDateTime updatedAt; // 修改时间。
}
