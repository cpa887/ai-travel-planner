package com.example.backend.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.example.backend.entity.ScenicSpot;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.ScenicSpotMapper;

/**
 * 景点公共查询服务，供景点管理和分类绑定等业务复用。
 */
@Service
@RequiredArgsConstructor
public class ScenicSpotQueryService {

  private final ScenicSpotMapper scenicSpotMapper;

  public ScenicSpot findByIdOrThrow(Long id) {
    ScenicSpot scenicSpot = scenicSpotMapper.selectById(id);

    if (scenicSpot == null)
      throw new BusinessException(HttpStatus.NOT_FOUND, "景点不存在");

    return scenicSpot;
  }

  /**
   * 查询上架景点，供公开详情和添加收藏使用。
   */
  public ScenicSpot findOnSaleByIdOrThrow(Long id) {
    ScenicSpot scenicSpot = scenicSpotMapper.selectById(id);

    // 保留公开详情和收藏原来的状态码、提示及判断规则。
    if (scenicSpot == null || !"ON_SALE".equals(scenicSpot.getStatus())) {
      throw new BusinessException(
        HttpStatus.NOT_FOUND,
        "景点不存在或已下架"
      );
    }

    return scenicSpot;
  }
}
