package com.example.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 用户注册请求。
 * 这里只接收注册需要的字段。
 * 不定义 role 字段，避免客户端通过注册接口指定 ADMIN。
 */
public record RegisterRequest(
  @NotBlank(message = "用户名不能为空")
  @Size(min = 3, max = 32, message = "用户名长度必须为 3 到 32 个字符")
  String username, // 登录用户名。
  @NotBlank(message = "密码不能为空")
  @Size(min = 8, max = 64, message = "密码长度必须为 8 到 64 个字符")
  String password, // 用户密码。
  @NotBlank(message = "昵称不能为空")
  @Size(max = 50, message = "昵称长度不能超过 50 个字符")
  String nickname // 用户昵称。
) {
}
