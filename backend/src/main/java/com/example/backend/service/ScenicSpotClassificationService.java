package com.example.backend.service;

import com.example.backend.entity.ScenicCategory;
import com.example.backend.entity.ScenicTag;

import java.util.List;

public interface ScenicSpotClassificationService {

  /**
   * 为景点重新绑定一个分类。
   * 新分类绑定成功前，会先删除旧分类。
   */
  void replaceCategory(Long scenicSpotId, Long categoryId);

  /**
   * 为景点重新绑定多个标签。
   * 传入空列表表示清空景点的全部标签。
   */
  void replaceTags(Long scenicSpotId, List<Long> tagIds);

  /**
   * 查询景点当前绑定的分类。
   */
  ScenicCategory getCategory(Long scenicSpotId);

  /**
   * 查询景点当前绑定的全部标签。
   */
  List<ScenicTag> getTags(Long scenicSpotId);

}
