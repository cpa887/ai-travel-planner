package com.example.backend.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 景点收藏实体，对应 favorite 表。
 */
@Data
@TableName("favorite")
public class Favorite {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id; // 收藏记录主键，由数据库自动生成。
  @TableField("user_id")
  private Long userId; // 收藏所属用户，后续由后端根据登录身份设置。
  @TableField("scenic_spot_id")
  private Long scenicSpotId; // 被收藏的景点 ID。
  @TableField("created_at")
  private LocalDateTime createdAt; // 收藏创建时间。
}
