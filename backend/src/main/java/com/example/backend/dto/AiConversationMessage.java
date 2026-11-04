package com.example.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Spring Boot 保存的对话消息。
 * 不保存系统提示词，也不保存模型思考过程。
 */
public record AiConversationMessage(
  @NotBlank
  @Pattern(regexp = "user|assistant")
  String role,// 角色由后端指定，不允许用户提交 system 角色。

  @NotBlank
  @Size(max = 2000)
  String content // 限制每条消息长度，避免对话上下文无限增大。
) {
}
