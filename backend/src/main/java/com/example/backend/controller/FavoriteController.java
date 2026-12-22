package com.example.backend.controller;

import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.example.backend.common.Result;
import com.example.backend.service.FavoriteService;
import com.example.backend.vo.FavoriteScenicSpotVO;

/**
 * 景点收藏接口。
 */
@RestController
@RequestMapping("/api/favorites/scenic-spots")
@RequiredArgsConstructor
public class FavoriteController {

  private final FavoriteService favoriteService;

  /**
   * 收藏景点。
   * POST /api/favorites/scenic-spots/{scenicSpotId}
   */
  @PostMapping("/{scenicSpotId}")
  public Result<Void> add(
    @PathVariable Long scenicSpotId,
    Authentication authentication
  ) {
    favoriteService.addScenicSpot(authentication.getName(), scenicSpotId);
    return Result.success();
  }

  /**
   * 查询当前用户的景点收藏列表。
   * GET /api/favorites/scenic-spots
   */
  @GetMapping
  public Result<List<FavoriteScenicSpotVO>> list(
    Authentication authentication
  ) {
    return Result.success(
      favoriteService.listScenicSpots(authentication.getName())
    );
  }

  /**
   * 查询当前用户是否收藏某个景点。
   * GET /api/favorites/scenic-spots/{scenicSpotId}/status
   */
  @GetMapping("/{scenicSpotId}/status")
  public Result<Map<String, Boolean>> status(
    @PathVariable Long scenicSpotId,
    Authentication authentication
  ) {
    boolean favorite = favoriteService.isScenicSpotFavorite(authentication.getName(), scenicSpotId);
    return Result.success(Map.of("favorite", favorite));
  }

  /**
   * 取消收藏景点。
   * DELETE /api/favorites/scenic-spots/{scenicSpotId}
   */
  @DeleteMapping("/{scenicSpotId}")
  public Result<Void> remove(
    @PathVariable Long scenicSpotId,
    Authentication authentication
  ) {
    favoriteService.removeScenicSpot(authentication.getName(), scenicSpotId);
    return Result.success();
  }
}
