package com.example.backend.service;

import com.example.backend.vo.FavoriteScenicSpotVO;

import java.util.List;

public interface FavoriteService {

  /**
   * 收藏景点。
   */
  void addScenicSpot(String username, Long scenicSpotId);

  /**
   * 查询当前用户的景点收藏列表。
   */
  List<FavoriteScenicSpotVO> listScenicSpots(String username);

  /**
   * 取消当前用户对某个景点的收藏。
   */
  void removeScenicSpot(String username, Long scenicSpotId);

  /**
   * 查询当前用户是否收藏了某个景点。
   */
  boolean isScenicSpotFavorite(String username, Long scenicSpotId);

}
