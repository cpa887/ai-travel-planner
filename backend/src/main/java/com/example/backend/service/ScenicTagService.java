package com.example.backend.service;

import com.example.backend.common.PageResult;
import com.example.backend.dto.ScenicTagRequest;
import com.example.backend.entity.ScenicTag;

import java.util.List;

/**
 * 景点标签业务接口。
 */
public interface ScenicTagService {

  /** 查询用户端标签。 */
  List<ScenicTag> listAll();

  /** 新增标签。 */
  ScenicTag create(ScenicTagRequest request);

  /** 管理员分页查询标签，支持按名称模糊搜索。 */
  PageResult<ScenicTag> listForAdmin(long page, long pageSize, String name);

  /** 修改标签。 */
  ScenicTag update(Long id, ScenicTagRequest request);

  /** 删除标签；已被景点使用时拒绝删除。 */
  void delete(Long id);

  /** 根据 ID 查询标签，不存在时抛出业务异常。 */
  ScenicTag findByIdOrThrow(Long id);

}
