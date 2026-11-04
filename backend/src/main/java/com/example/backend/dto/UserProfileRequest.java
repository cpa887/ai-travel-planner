package com.example.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 修改当前用户个人资料的请求。
 * 用户名、角色和状态不放在这里，
 */
public record UserProfileRequest(
  @NotBlank(message = "昵称不能为空")
  @Size(max = 50, message = "昵称长度不能超过 50 个字符")
  String nickname, // 昵称
  @Email(message = "邮箱格式不正确")
  @Size(max = 255, message = "邮箱长度不能超过 255 个字符")
  String email, // 邮箱
  @Size(max = 1000, message = "个人简介长度不能超过 1000 个字符")
  String bio // 个人简介
) {
}
