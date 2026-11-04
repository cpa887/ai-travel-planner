package com.example.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 管理员修改用户状态的请求。
 */
public record AdminUserStatusRequest(
  @NotBlank(message = "用户状态不能为空")
  @Pattern(
    regexp = "ACTIVE|DISABLED",
    message = "用户状态只能是 ACTIVE 或 DISABLED"
  )
  String status // 用户状态
) {
}
