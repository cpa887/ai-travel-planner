package com.example.backend.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.backend.entity.ScenicCategory;
import com.example.backend.entity.ScenicSpotCategory;
import com.example.backend.entity.ScenicSpotTag;
import com.example.backend.entity.ScenicTag;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.ScenicCategoryMapper;
import com.example.backend.mapper.ScenicSpotCategoryMapper;
import com.example.backend.mapper.ScenicSpotTagMapper;
import com.example.backend.mapper.ScenicTagMapper;
import com.example.backend.service.ScenicCategoryService;
import com.example.backend.service.ScenicSpotClassificationService;
import com.example.backend.service.ScenicSpotQueryService;

/**
 * 景点分类和标签绑定业务服务。
 */
@Service
@RequiredArgsConstructor
public class ScenicSpotClassificationServiceImpl implements ScenicSpotClassificationService {
  private final ScenicCategoryMapper scenicCategoryMapper; // 分类表 Mapper。
  private final ScenicTagMapper scenicTagMapper; // 标签表 Mapper。
  private final ScenicSpotCategoryMapper scenicSpotCategoryMapper; // 景点分类关联表 Mapper。
  private final ScenicSpotTagMapper scenicSpotTagMapper; // 景点标签关联表 Mapper。
  private final ScenicSpotQueryService scenicSpotQueryService; // 景点查询业务服务。
  private final ScenicCategoryService scenicCategoryService; // 分类业务服务。

  @Transactional
  @Override
  // 在同一事务内替换分类；categoryId 为 null 时解除绑定。
  public void replaceCategory(Long scenicSpotId, Long categoryId) {
    scenicSpotQueryService.findByIdOrThrow(scenicSpotId);

    // 未绑定分类
    if (categoryId == null) {
      scenicSpotCategoryMapper.delete(
        new LambdaQueryWrapper<ScenicSpotCategory>()
          .eq(ScenicSpotCategory::getScenicSpotId, scenicSpotId)
      );
      return;   // 清空操作已经完成，不再执行后面的分类查询。
    }

    scenicCategoryService.findByIdOrThrow(categoryId); // 检查分类是否存在

    // 先删除景点原来的分类
    scenicSpotCategoryMapper.delete(
      new LambdaQueryWrapper<ScenicSpotCategory>()
        .eq(ScenicSpotCategory::getScenicSpotId, scenicSpotId)
    );

    // 再保存新的分类
    ScenicSpotCategory relation = new ScenicSpotCategory();
    relation.setScenicSpotId(scenicSpotId);
    relation.setCategoryId(categoryId);

    scenicSpotCategoryMapper.insert(relation);
  }

  @Transactional
  @Override
  // 全量替换标签；null 或空列表表示清空全部标签关联。
  public void replaceTags(Long scenicSpotId, List<Long> tagIds) {
    scenicSpotQueryService.findByIdOrThrow(scenicSpotId);

    // 防止请求传入 null
    List<Long> safeTagIds =
      tagIds == null
        ? Collections.emptyList()
        : tagIds;

    // 去重，避免同一标签重复插入
    List<Long> distinctTagIds = safeTagIds
      .stream()
      .distinct()
      .toList();

    // 先检查所有标签，避免删除旧标签后才发现新标签无效
    for (Long tagId : distinctTagIds) {
      ScenicTag tag = scenicTagMapper.selectById(tagId);
      if (tag == null) {
        throw new BusinessException(HttpStatus.BAD_REQUEST, "标签不存在：" + tagId);
      }
    }

    // 删除景点原来的全部标签
    scenicSpotTagMapper.delete(
      new LambdaQueryWrapper<ScenicSpotTag>()
        .eq(ScenicSpotTag::getScenicSpotId, scenicSpotId)
    );

    // 重新插入新的标签关系
    for (Long tagId : distinctTagIds) {
      ScenicSpotTag relation = new ScenicSpotTag();
      relation.setScenicSpotId(scenicSpotId);
      relation.setTagId(tagId);

      scenicSpotTagMapper.insert(relation);
    }
  }

  @Override
  public ScenicCategory getCategory(Long scenicSpotId) {
    scenicSpotQueryService.findByIdOrThrow(scenicSpotId);

    ScenicSpotCategory relation =
      scenicSpotCategoryMapper.selectOne(
        new LambdaQueryWrapper<ScenicSpotCategory>()
          .eq(ScenicSpotCategory::getScenicSpotId, scenicSpotId)
      );

    if (relation == null) {
      return null;
    }

    return scenicCategoryMapper.selectById(relation.getCategoryId());
  }

  @Override
  public List<ScenicTag> getTags(Long scenicSpotId) {
    scenicSpotQueryService.findByIdOrThrow(scenicSpotId);

    List<ScenicSpotTag> relations =
      scenicSpotTagMapper.selectList(
        new LambdaQueryWrapper<ScenicSpotTag>()
          .eq(ScenicSpotTag::getScenicSpotId, scenicSpotId)
      );

    if (relations.isEmpty()) {
      return List.of();
    }

    List<ScenicTag> tags = new ArrayList<>();
    for (ScenicSpotTag relation : relations) {
      ScenicTag tag = scenicTagMapper.selectById(relation.getTagId());
      if (tag != null) {
        tags.add(tag);
      }
    }

    return tags;
  }
}
