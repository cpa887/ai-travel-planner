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
import com.example.backend.dto.ScenicCategoryRequest;
import com.example.backend.entity.ScenicCategory;
import com.example.backend.entity.ScenicSpotCategory;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.ScenicCategoryMapper;
import com.example.backend.mapper.ScenicSpotCategoryMapper;
import com.example.backend.service.ScenicCategoryService;
import com.example.backend.util.TextNormalizer;

/**
 * 景点分类业务服务。
 */
@Service
@RequiredArgsConstructor
public class ScenicCategoryServiceImpl implements ScenicCategoryService {

  private final ScenicCategoryMapper scenicCategoryMapper; // 分类表数据访问对象。
  private final ScenicSpotCategoryMapper scenicSpotCategoryMapper; // 景点分类关联表数据访问对象。

  @Override
  public List<ScenicCategory> listAll() {
    LambdaQueryWrapper<ScenicCategory> wrapper = new LambdaQueryWrapper<>();
    wrapper.orderByAsc(ScenicCategory::getId);  // 按 ID 升序排序
    return scenicCategoryMapper.selectList(wrapper);
  }

  @Override
  public ScenicCategory create(ScenicCategoryRequest request) {
    String name = TextNormalizer.trimToNull(request.name());
    checkDuplicateName(name, null);

    ScenicCategory category = new ScenicCategory();
    category.setName(name);
    category.setDescription(request.description());

    scenicCategoryMapper.insert(category);

    return category;
  }

  @Override
  public PageResult<ScenicCategory> listForAdmin(long page, long pageSize, String name) {
    PaginationSupport.validate(page, pageSize);
    LambdaQueryWrapper<ScenicCategory> wrapper = new LambdaQueryWrapper<>();

    if (TextNormalizer.hasEffectiveText(name)) {
      String value = TextNormalizer.trimToNull(name);
      wrapper.like(ScenicCategory::getName, value);
    }

    wrapper.orderByAsc(ScenicCategory::getId);

    Page<ScenicCategory> categoryPage = new Page<>(page, pageSize);
    Page<ScenicCategory> result = scenicCategoryMapper.selectPage(categoryPage, wrapper);

    return PageResult.from(result);
  }

  @Override
  public ScenicCategory update(Long id, ScenicCategoryRequest request) {
    findByIdOrThrow(id); // 检查分类是否存在。
    String name = TextNormalizer.trimToNull(request.name());
    checkDuplicateName(name, id); // 检查分类名称是否重复

    ScenicCategory category = new ScenicCategory();
    category.setId(id);
    category.setName(name);
    category.setDescription(request.description());

    scenicCategoryMapper.updateById(category);

    // 重新查询，返回数据库实际保存的数据。
    return findByIdOrThrow(id);
  }

  @Transactional
  @Override
  public void delete(Long id) {
    findByIdOrThrow(id);

    // 检查分类是否被景点使用
    long usedCount = scenicSpotCategoryMapper.selectCount(
      new LambdaQueryWrapper<ScenicSpotCategory>()
        .eq(ScenicSpotCategory::getCategoryId, id)
    );

    if (usedCount > 0) {
      throw new BusinessException(
        HttpStatus.CONFLICT,
        "该分类仍被景点使用，不能删除"
      );
    }

    scenicCategoryMapper.deleteById(id);
  }

  @Override
  public ScenicCategory findByIdOrThrow(Long id) {
    ScenicCategory category = scenicCategoryMapper.selectById(id);

    if (category == null) {
      throw new BusinessException(
        HttpStatus.NOT_FOUND,
        "分类不存在"
      );
    }

    return category;
  }

  /**
   * 检查分类名称是否重复。
   * 修改分类时，需要排除当前分类自己的 ID。
   */
  private void checkDuplicateName(String name, Long excludeId) {
    LambdaQueryWrapper<ScenicCategory> wrapper = new LambdaQueryWrapper<>();
    wrapper.eq(ScenicCategory::getName, name);

    if (excludeId != null) {
      wrapper.ne(ScenicCategory::getId, excludeId);
    }

    long count = scenicCategoryMapper.selectCount(wrapper);
    if (count > 0) {
      throw new BusinessException(
        HttpStatus.CONFLICT,
        "分类名称已存在"
      );
    }
  }
}
