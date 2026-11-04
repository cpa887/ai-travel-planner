package com.example.backend.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/**
 * 删除当前草稿时提交读取到的版本。
 * 对话 ID 来自路径，用户身份来自登录凭证。
 */
public record AiDraftDeleteRequest(
  @NotNull
  // 对话版本时间；前端原样回传，用于识别过时的草稿操作。
  Instant updatedAt
) {
}
