package com.example.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 用户向当前对话发送一条消息。
 * 对话 ID 放在接口路径中，用户身份由后端获取。
 */
public record AiConversationMessageRequest(
  @NotBlank(message = "请输入消息内容")
  @Size(max = 2000, message = "消息内容不能超过 2000 字符")
  String content  // 拒绝空白消息，并与已保存消息的长度限制保持一致。
) {
}
