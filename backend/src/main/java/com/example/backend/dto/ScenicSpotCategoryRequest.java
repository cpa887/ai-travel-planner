package com.example.backend.dto;

import jakarta.validation.constraints.Positive;

/**
 * 重新配置景点分类。
 * categoryId 为 null：清空分类。
 * categoryId 为正整数：绑定指定分类。
 */
public record ScenicSpotCategoryRequest(
  // @Positive 允许 null，但拒绝 0 和负数。
  @Positive(message = "分类 ID 必须大于0")
  Long categoryId // 分类 ID
) {
}
