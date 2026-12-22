package com.example.backend.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;

/**
 * 为景点重新绑定多个标签时的请求参数。
 */
public record ScenicSpotTagsRequest(
  @NotNull(message = "请提供标签 ID 列表，清空标签请传空数组")
  List<Long> tagIds // 标签 ID 列表
) {
}
