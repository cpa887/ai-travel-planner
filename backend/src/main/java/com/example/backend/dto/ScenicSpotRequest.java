package com.example.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 管理员新增或修改景点时使用的请求参数。
 */
public record ScenicSpotRequest(
  @NotBlank(message = "景点名称不能为空")
  @Size(max = 100, message = "景点名称不能超过100个字符")
  String name, // 景点名称
  @NotBlank(message = "城市不能为空")
  @Size(max = 50, message = "城市不能超过50个字符")
  String city, // 城市
  @Size(max = 500, message = "简介不能超过500个字符")
  String description, // 简介
  String detail,// 详细描述
  @Size(max = 255, message = "地址不能超过255个字符")
  String address, // 地址
  @Size(max = 255, message = "开放时间不能超过255个字符")
  String openingHours, // 开放时间
  @Positive(message = "推荐游玩时长必须大于0")
  Integer suggestedMinutes, // 推荐游玩时长
  @Size(max = 500, message = "图片地址不能超过500个字符")
  String coverImageUrl // 图片地址
) {
}
