package com.example.backend.service;

import com.example.backend.common.PageResult;
import com.example.backend.dto.ScenicSpotRequest;
import com.example.backend.entity.ScenicSpot;

public interface ScenicSpotService {

  /**
   * 查询用户端公开景点。
   * 支持城市、关键词、分类和标签组合筛选。
   */
  PageResult<ScenicSpot> listPublic(long page, long pageSize, String city, String keyword, Long categoryId, Long tagId);

  /**
   * 查询公开景点详情，并增加浏览量。
   */
  ScenicSpot getPublicDetail(Long id);

  /**
   * 管理员新增景点。
   */
  ScenicSpot create(ScenicSpotRequest request);

  /**
   * 管理员查询全部景点。
   */
  PageResult<ScenicSpot> listForAdmin(long page, long pageSize, String city, String keyword);

  /**
   * 管理员修改景点。
   */
  ScenicSpot update(Long id, ScenicSpotRequest request);

  /**
   * 管理员下架景点。
   */
  ScenicSpot takeOffline(Long id);

  /**
   * 管理员上架景点。
   */
  ScenicSpot putOnline(Long id);

}
