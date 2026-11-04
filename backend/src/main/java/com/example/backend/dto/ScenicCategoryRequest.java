package com.example.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 管理员新增或修改景点分类时的请求参数。
 */
public record ScenicCategoryRequest(
  @NotBlank(message = "分类名称不能为空")
  @Size(max = 100, message = "分类名称不能超过100个字符")
  String name, // 分类名称
  @Size(max = 500, message = "分类描述不能超过500个字符")
  String description // 分类描述
) {
}
