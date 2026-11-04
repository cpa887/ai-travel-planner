package com.example.backend.vo;

import com.example.backend.entity.ScenicSpot;

import java.time.LocalDateTime;

/**
 * 当前用户的景点收藏列表返回对象。
 * 不直接返回 Favorite 实体，
 * 而是把收藏时间和景点展示信息组合在一起。
 */
public record FavoriteScenicSpotVO(
  Long favoriteId,
  Long scenicSpotId,
  String name,
  String city,
  String coverImageUrl,
  String scenicSpotStatus,
  boolean available,
  LocalDateTime createdAt
) {

  /**
   * 根据收藏记录和景点实体创建响应对象。
   */
  public static FavoriteScenicSpotVO from(Long favoriteId, LocalDateTime createdAt, ScenicSpot scenicSpot) {
    return new FavoriteScenicSpotVO(
      favoriteId,
      scenicSpot.getId(),
      scenicSpot.getName(),
      scenicSpot.getCity(),
      scenicSpot.getCoverImageUrl(),
      scenicSpot.getStatus(),
      "ON_SALE".equals(scenicSpot.getStatus()),
      createdAt
    );
  }
}
