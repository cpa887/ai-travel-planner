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
import com.example.backend.dto.ScenicTagRequest;
import com.example.backend.entity.ScenicSpotTag;
import com.example.backend.entity.ScenicTag;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.ScenicSpotTagMapper;
import com.example.backend.mapper.ScenicTagMapper;
import com.example.backend.service.ScenicTagService;
import com.example.backend.util.TextNormalizer;

/**
 * 景点标签业务服务。
 */
@Service
@RequiredArgsConstructor
public class ScenicTagServiceImpl implements ScenicTagService {

  private final ScenicTagMapper scenicTagMapper; // 标签表 Mapper。
  private final ScenicSpotTagMapper scenicSpotTagMapper; // 景点标签关联表 Mapper。

  @Override
  public List<ScenicTag> listAll() {
    LambdaQueryWrapper<ScenicTag> wrapper = new LambdaQueryWrapper<>();
    wrapper.orderByAsc(ScenicTag::getId);
    return scenicTagMapper.selectList(wrapper);
  }

  @Override
  public ScenicTag create(ScenicTagRequest request) {
    String name = TextNormalizer.trimToNull(request.name());
    checkDuplicateName(name, null);

    ScenicTag tag = new ScenicTag();
    tag.setName(name);
    tag.setDescription(request.description());

    scenicTagMapper.insert(tag);

    return tag;
  }

  @Override
  public PageResult<ScenicTag> listForAdmin(long page, long pageSize, String name) {
    PaginationSupport.validate(page, pageSize);
    LambdaQueryWrapper<ScenicTag> wrapper = new LambdaQueryWrapper<>();

    if (TextNormalizer.hasEffectiveText(name)) {
      String value = TextNormalizer.trimToNull(name);
      wrapper.like(ScenicTag::getName, value);
    }

    wrapper.orderByAsc(ScenicTag::getId);

    Page<ScenicTag> tagPage = new Page<>(page, pageSize);
    Page<ScenicTag> result = scenicTagMapper.selectPage(tagPage, wrapper);

    return PageResult.from(result);
  }

  @Override
  public ScenicTag update(Long id, ScenicTagRequest request) {
    findByIdOrThrow(id);
    String name = TextNormalizer.trimToNull(request.name());
    checkDuplicateName(name, id); // 检查标签名称是否重复

    ScenicTag tag = new ScenicTag();
    tag.setId(id);
    tag.setName(name);
    tag.setDescription(request.description());

    scenicTagMapper.updateById(tag);

    return findByIdOrThrow(id);
  }

  @Transactional
  @Override
  public void delete(Long id) {
    findByIdOrThrow(id);

    long usedCount = scenicSpotTagMapper.selectCount(
      new LambdaQueryWrapper<ScenicSpotTag>()
        .eq(ScenicSpotTag::getTagId, id)
    );

    if (usedCount > 0) {
      throw new BusinessException(
        HttpStatus.CONFLICT,
        "该标签仍被景点使用，不能删除"
      );
    }

    scenicTagMapper.deleteById(id);
  }

  @Override
  public ScenicTag findByIdOrThrow(Long id) {
    ScenicTag tag = scenicTagMapper.selectById(id);

    if (tag == null) {
      throw new BusinessException(
        HttpStatus.NOT_FOUND,
        "标签不存在"
      );
    }

    return tag;
  }

  private void checkDuplicateName(String name, Long excludeId) {
    LambdaQueryWrapper<ScenicTag> wrapper = new LambdaQueryWrapper<>();

    wrapper.eq(ScenicTag::getName, name);

    if (excludeId != null) {
      wrapper.ne(ScenicTag::getId, excludeId);
    }

    long count = scenicTagMapper.selectCount(wrapper);

    if (count > 0) {
      throw new BusinessException(
        HttpStatus.CONFLICT,
        "标签名称已存在"
      );
    }
  }
}
