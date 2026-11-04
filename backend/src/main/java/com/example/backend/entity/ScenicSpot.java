package com.example.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 景点实体。
 * 对应数据库中的 scenic_spot 表。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("scenic_spot") // 指定对应的数据表
public class ScenicSpot {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id; // 景点主键
  @TableField("name")
  private String name; // 景点名称
  @TableField("city")
  private String city; // 景点城市
  @TableField("description")
  private String description; // 景点简介
  @TableField("address")
  private String address; // 景点地址
  @TableField("detail")
  private String detail; // 景点详情
  @TableField("opening_hours")
  private String openingHours; // 景点开放时间
  @TableField("suggested_minutes")
  private Integer suggestedMinutes; // 景点建议游玩时间
  @TableField("cover_image_url")
  private String coverImageUrl; // 景点封面图片 URL
  @TableField("status")
  private String status; // 景点状态
  @TableField("view_count")
  private Long viewCount; // 景点浏览次数
  @TableField("created_at")
  private LocalDateTime createdAt; // 景点创建时间
  @TableField("updated_at")
  private LocalDateTime updatedAt; // 景点更新时间
  @TableField(exist = false)
  private ScenicCategory category; // 景点所属分类。这个字段不对应 scenic_spot 表中的数据库列，只用于返回详情接口数据。
  @TableField(exist = false)
  private List<ScenicTag> tags; // 景点所属标签。这个字段同样不对应数据库列，只用于返回详情接口数据。
}
