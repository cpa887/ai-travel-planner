package com.example.backend.service.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.example.backend.entity.AppUser;
import com.example.backend.entity.Favorite;
import com.example.backend.entity.ScenicSpot;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.FavoriteMapper;
import com.example.backend.mapper.ScenicSpotMapper;
import com.example.backend.service.FavoriteService;
import com.example.backend.service.ScenicSpotQueryService;
import com.example.backend.service.UserService;
import com.example.backend.vo.FavoriteScenicSpotVO;

/**
 * 景点收藏业务服务。
 * 用户身份由后端根据当前登录用户名确定。
 */
@Service
@RequiredArgsConstructor
public class FavoriteServiceImpl implements FavoriteService {

  private final FavoriteMapper favoriteMapper; // 景点收藏数据访问接口。
  private final ScenicSpotMapper scenicSpotMapper; // 景点数据访问接口。
  private final ScenicSpotQueryService scenicSpotQueryService; // 景点查询服务。
  private final UserService userService; // 用户服务。

  @Override
  public void addScenicSpot(String username, Long scenicSpotId) {
    AppUser user = userService.getCurrentUserEntity(username);
    scenicSpotQueryService.findOnSaleByIdOrThrow(scenicSpotId);

    if (isScenicSpotFavorite(username, scenicSpotId)) {
      throw new BusinessException(
        HttpStatus.CONFLICT, "你已经收藏过这个景点");
    }

    Favorite favorite = new Favorite();
    favorite.setUserId(user.getId());
    favorite.setScenicSpotId(scenicSpotId);

    favoriteMapper.insert(favorite);
  }

  @Override
  public List<FavoriteScenicSpotVO> listScenicSpots(String username) {
    AppUser user = userService.getCurrentUserEntity(username);

    List<Favorite> favorites = favoriteMapper.selectList(
      Wrappers.<Favorite>lambdaQuery()
        .eq(Favorite::getUserId, user.getId())
        .orderByDesc(Favorite::getCreatedAt)
        .orderByDesc(Favorite::getId)
    );

    if (favorites.isEmpty()) {
      return List.of();
    }

    // 收集景点 ID，一次查询所有收藏的景点。
    List<Long> scenicSpotIds = favorites.stream()
      .map(Favorite::getScenicSpotId)
      .distinct()
      .toList();
    List<ScenicSpot> scenicSpots = scenicSpotMapper.selectList(
      Wrappers.<ScenicSpot>lambdaQuery()
        .in(ScenicSpot::getId, scenicSpotIds)
    );
    // 按景点 ID 建立映射，方便组装收藏列表。
    Map<Long, ScenicSpot> scenicSpotMap = scenicSpots.stream()
      .collect(
        Collectors
          .toMap(ScenicSpot::getId, Function.identity()));

    List<FavoriteScenicSpotVO> result = new ArrayList<>();
    // 按收藏记录的顺序组装，保持最新收藏排在前面。
    for (Favorite favorite : favorites) {
      ScenicSpot scenicSpot = scenicSpotMap.get(favorite.getScenicSpotId());
      if (scenicSpot == null) {
        continue;
      }
      result.add(FavoriteScenicSpotVO.from(favorite.getId(), favorite.getCreatedAt(), scenicSpot));
    }

    return result;
  }

  @Override
  public void removeScenicSpot(String username, Long scenicSpotId) {
    AppUser user = userService.getCurrentUserEntity(username);
    scenicSpotQueryService.findByIdOrThrow(scenicSpotId);// 检查存在性

    // 必须同时限制用户 ID 和景点 ID，
    // 避免删除其他用户对同一个景点的收藏。
    favoriteMapper.delete(
      Wrappers.<Favorite>lambdaQuery()
        .eq(Favorite::getUserId, user.getId())
        .eq(Favorite::getScenicSpotId, scenicSpotId)
    );
  }

  @Override
  public boolean isScenicSpotFavorite(String username, Long scenicSpotId) {
    AppUser user = userService.getCurrentUserEntity(username);
    scenicSpotQueryService.findByIdOrThrow(scenicSpotId);// 检查存在性

    Favorite favorite = favoriteMapper.selectOne(
      Wrappers.<Favorite>lambdaQuery()
        .eq(Favorite::getUserId, user.getId())
        .eq(Favorite::getScenicSpotId, scenicSpotId)
    );

    return favorite != null;
  }
}
