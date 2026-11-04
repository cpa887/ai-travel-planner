package com.example.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 管理员新增或修改景点标签时的请求参数。
 */
public record ScenicTagRequest(
  @NotBlank(message = "标签名称不能为空")
  @Size(max = 100, message = "标签名称不能超过100个字符")
  String name, // 标签名称
  @Size(max = 500, message = "标签描述不能超过500个字符")
  String description // 标签描述
) {
}
