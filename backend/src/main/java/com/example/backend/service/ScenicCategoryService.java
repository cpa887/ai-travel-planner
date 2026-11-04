package com.example.backend.service;

import com.example.backend.common.PageResult;
import com.example.backend.dto.ScenicCategoryRequest;
import com.example.backend.entity.ScenicCategory;

import java.util.List;

public interface ScenicCategoryService {

  /**
   * 查询用户端可以使用的分类。
   */
  List<ScenicCategory> listAll();

  /**
   * 新增分类。
   */
  ScenicCategory create(ScenicCategoryRequest request);

  /**
   * 管理员分页查询分类，支持按名称模糊搜索。
   */
  PageResult<ScenicCategory> listForAdmin(long page, long pageSize, String name);

  /**
   * 修改分类。
   */
  ScenicCategory update(Long id, ScenicCategoryRequest request);

  /**
   * 删除分类。
   * 删除前必须检查分类是否仍然被景点使用。
   */
  void delete(Long id);

  /**
   * 根据 ID 查询分类。
   * 如果分类不存在，统一返回 404。
   */
  ScenicCategory findByIdOrThrow(Long id);

}
