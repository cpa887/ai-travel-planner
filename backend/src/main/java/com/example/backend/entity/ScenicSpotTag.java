package com.example.backend.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 景点与标签的关联实体。
 * 一个景点可以绑定多个标签。
 * 对应数据库表：scenic_spot_tag
 */
@Data
@TableName("scenic_spot_tag")
public class ScenicSpotTag {
  @TableField("scenic_spot_id")
  private Long scenicSpotId; // 景点 ID。
  @TableField("tag_id")
  private Long tagId; // 标签 ID。
}
