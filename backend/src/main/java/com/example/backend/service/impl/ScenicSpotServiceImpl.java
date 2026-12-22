package com.example.backend.service.impl;

import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.backend.common.PageResult;
import com.example.backend.common.PaginationSupport;
import com.example.backend.dto.ScenicSpotRequest;
import com.example.backend.entity.*;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.*;
import com.example.backend.service.*;
import com.example.backend.util.CityNameNormalizer;
import com.example.backend.util.TextNormalizer;

/**
 * 景点业务服务。
 */
@Service
@RequiredArgsConstructor
public class ScenicSpotServiceImpl implements ScenicSpotService {

  private final ScenicSpotMapper scenicSpotMapper; // 景点表 Mapper。
  private final ScenicSpotCategoryMapper scenicSpotCategoryMapper; // 景点分类表 Mapper。
  private final ScenicSpotTagMapper scenicSpotTagMapper; // 景点标签表 Mapper。
  private final ScenicTagService scenicTagService; // 标签服务。
  private final ScenicCategoryService scenicCategoryService; // 分类服务。
  private final ScenicSpotClassificationService scenicSpotClassificationService; // 景点分类和标签绑定服务。
  private final ScenicSpotQueryService scenicSpotQueryService; // 景点查询服务。

  @Override
  public PageResult<ScenicSpot> listPublic(long page, long pageSize, String city, String keyword, Long categoryId, Long tagId){
    PaginationSupport.validate(page, pageSize);    // 在查询或筛选前校验，避免非法分页参数进入数据访问层。
    LambdaQueryWrapper<ScenicSpot> wrapper = new LambdaQueryWrapper<>();

    wrapper.eq(ScenicSpot::getStatus, "ON_SALE");    // 用户端永远只显示上架景点

    // 分类筛选
    if (categoryId != null) {
      scenicCategoryService.findByIdOrThrow(categoryId);

      List<ScenicSpotCategory> relations =
        scenicSpotCategoryMapper.selectList(
          new LambdaQueryWrapper<ScenicSpotCategory>()
            .eq(ScenicSpotCategory::getCategoryId, categoryId)
        );

      List<Long> spotIds = relations.stream()
        .map(ScenicSpotCategory::getScenicSpotId)
        .toList();

      // 分类存在，但没有绑定任何景点时返回空列表
      if (spotIds.isEmpty()) {
        return new PageResult<>(List.of(), page, pageSize, 0, 0);
      }

      wrapper.in(ScenicSpot::getId, spotIds);
    }

    // 标签筛选
    if (tagId != null) {
      scenicTagService.findByIdOrThrow(tagId);

      List<ScenicSpotTag> relations =
        scenicSpotTagMapper.selectList(
          new LambdaQueryWrapper<ScenicSpotTag>()
            .eq(ScenicSpotTag::getTagId, tagId)
        );

      List<Long> spotIds = relations.stream()
        .map(ScenicSpotTag::getScenicSpotId)
        .toList();

      // 标签存在，但没有绑定任何景点时返回空列表
      if (spotIds.isEmpty()) {
        return new PageResult<>(List.of(), page, pageSize, 0, 0);
      }

      wrapper.in(ScenicSpot::getId, spotIds);
    }

    // 城市筛选
    List<String> cities = CityNameNormalizer.aliases(city);
    if (!cities.isEmpty()) {
      wrapper.in(ScenicSpot::getCity, cities);
    }

    // 关键词搜索名称、城市和简介
    if (TextNormalizer.hasEffectiveText(keyword)) {
      String value = TextNormalizer.trimToNull(keyword);
      wrapper.and(condition -> condition
        .like(ScenicSpot::getName, value)
        .or()
        .like(ScenicSpot::getCity, value)
        .or()
        .like(ScenicSpot::getDescription, value)
      );
    }

    // 按Id升序排列
    wrapper.orderByAsc(ScenicSpot::getId);

    Page<ScenicSpot> scenicSpotPage = new Page<>(page, pageSize);
    Page<ScenicSpot> result = scenicSpotMapper.selectPage(scenicSpotPage, wrapper);

    return PageResult.from(result);
  }

  @Transactional
  @Override
  public ScenicSpot getPublicDetail(Long id) {
    int updatedRows = scenicSpotMapper.incrementViewCountIfOnSale(id);// 在数据库中原子递增，同时检查景点仍处于上架状态。
    if (updatedRows != 1) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "景点不存在或已下架");
    }

    ScenicSpot scenicSpot = scenicSpotQueryService.findOnSaleByIdOrThrow(id);    // 读取更新后的数据。
    scenicSpot.setCategory(scenicSpotClassificationService.getCategory(id));    // 查询景点所属分类
    scenicSpot.setTags(scenicSpotClassificationService.getTags(id));    // 查询景点所属标签

    return scenicSpot;
  }

  @Override
  public ScenicSpot create(ScenicSpotRequest request) {
    ScenicSpot scenicSpot = new ScenicSpot();// 把请求参数复制到实体对象
    scenicSpot.setName(TextNormalizer.trimToNull(request.name()));
    scenicSpot.setCity(TextNormalizer.trimToNull(request.city()));
    scenicSpot.setDescription(request.description());
    scenicSpot.setDetail(request.detail());
    scenicSpot.setAddress(request.address());
    scenicSpot.setOpeningHours(request.openingHours());
    scenicSpot.setSuggestedMinutes(request.suggestedMinutes());
    scenicSpot.setCoverImageUrl(request.coverImageUrl());
    scenicSpot.setStatus("ON_SALE");// 新增景点默认上架
    scenicSpot.setViewCount(0L);// 新增景点默认浏览量为 0

    scenicSpotMapper.insert(scenicSpot);

    return scenicSpot;
  }

  @Override
  public PageResult<ScenicSpot> listForAdmin(long page, long pageSize, String city, String keyword) {
    PaginationSupport.validate(page, pageSize); // 在查询或筛选前校验，避免非法分页参数进入数据访问层。

    LambdaQueryWrapper<ScenicSpot> wrapper = new LambdaQueryWrapper<>();

    // 按城市筛选
    List<String> cities = CityNameNormalizer.aliases(city);
    if (!cities.isEmpty()) {
      wrapper.in(ScenicSpot::getCity, cities);
    }

    // 按名称、城市或简介关键词搜索
    if (TextNormalizer.hasEffectiveText(keyword)) {
      String value = TextNormalizer.trimToNull(keyword);
      wrapper.and(condition -> condition
        .like(ScenicSpot::getName, value)
        .or()
        .like(ScenicSpot::getCity, value)
        .or()
        .like(ScenicSpot::getDescription, value)
      );
    }

    // 管理员查询按Id升序排列
    wrapper.orderByAsc(ScenicSpot::getId);

    Page<ScenicSpot> scenicSpotPage = new Page<>(page, pageSize);
    Page<ScenicSpot> result = scenicSpotMapper.selectPage(scenicSpotPage, wrapper);

    return PageResult.from(result);
  }

  @Override
  public ScenicSpot update(Long id, ScenicSpotRequest request) {
    scenicSpotQueryService.findByIdOrThrow(id);// 检查存在性

    // 使用独立更新对象，不携带数据库中的旧状态和旧浏览量。
    ScenicSpot scenicSpot = new ScenicSpot();
    scenicSpot.setId(id);// 更新基本信息
    scenicSpot.setName(TextNormalizer.trimToNull(request.name()));
    scenicSpot.setCity(TextNormalizer.trimToNull(request.city()));
    scenicSpot.setDescription(request.description());
    scenicSpot.setDetail(request.detail());
    scenicSpot.setAddress(request.address());
    scenicSpot.setOpeningHours(request.openingHours());
    scenicSpot.setSuggestedMinutes(request.suggestedMinutes());
    scenicSpot.setCoverImageUrl(request.coverImageUrl());

    scenicSpotMapper.updateById(scenicSpot);

    return scenicSpotQueryService.findByIdOrThrow(id);
  }

  @Override
  public ScenicSpot putOnline(Long id) {
    return updateStatus(id, "ON_SALE");
  }

  @Override
  public ScenicSpot takeOffline(Long id) {
    return updateStatus(id, "OFF_SALE");
  }

  /** 上下架共用局部更新，避免写回旧名称或浏览量。 */
  private ScenicSpot updateStatus(Long id, String status) {
    scenicSpotQueryService.findByIdOrThrow(id);
    ScenicSpot scenicSpot = new ScenicSpot();
    scenicSpot.setId(id);
    scenicSpot.setStatus(status);
    scenicSpotMapper.updateById(scenicSpot);
    return scenicSpotQueryService.findByIdOrThrow(id);
  }
}
