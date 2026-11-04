package com.example.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 用户登录请求。
 */
public record LoginRequest(
  @NotBlank(message = "用户名不能为空")
  @Size(max = 32, message = "用户名长度不能超过 32 个字符")
  String username, // 登录用户名。
  @NotBlank(message = "密码不能为空")
  String password // 用户输入的原始密码。
) {
}
