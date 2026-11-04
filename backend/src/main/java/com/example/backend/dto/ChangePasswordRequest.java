package com.example.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 修改密码请求。
 */
public record ChangePasswordRequest(
  @NotBlank(message = "旧密码不能为空")
  String oldPassword, // 旧密码
  @NotBlank(message = "新密码不能为空")
  @Size(min = 6, max = 100, message = "新密码长度必须为 6 到 100 个字符")
  String newPassword, // 新密码
  @NotBlank(message = "确认密码不能为空")
  String confirmPassword // 确认密码
) {
}
