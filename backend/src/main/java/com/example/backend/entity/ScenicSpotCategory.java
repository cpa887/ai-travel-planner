package com.example.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 景点与分类的关联实体。
 * 一个景点最多绑定一个分类。
 * 对应数据库表：scenic_spot_category
 */
@Data
@TableName("scenic_spot_category")
public class ScenicSpotCategory {
  // 使用关联景点的 ID 作为主键，由业务代码传入，不自动生成。
  @TableId(value = "scenic_spot_id", type = IdType.INPUT)
  private Long scenicSpotId; // 景点 ID。
  @TableField("category_id")
  private Long categoryId; // 分类 ID。
}
