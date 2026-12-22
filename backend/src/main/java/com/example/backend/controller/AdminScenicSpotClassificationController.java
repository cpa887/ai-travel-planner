package com.example.backend.controller;

import java.util.List;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import com.example.backend.common.Result;
import com.example.backend.dto.ScenicSpotCategoryRequest;
import com.example.backend.dto.ScenicSpotTagsRequest;
import com.example.backend.entity.ScenicCategory;
import com.example.backend.entity.ScenicTag;
import com.example.backend.service.ScenicSpotClassificationService;

/**
 * 管理员景点分类和标签绑定接口。
 * 由于路径以 /api/admin 开头，
 * 会自动受到 ADMIN 角色权限保护。
 */
@RestController
@RequestMapping("/api/admin/scenic-spots")
@RequiredArgsConstructor
public class AdminScenicSpotClassificationController {
  private final ScenicSpotClassificationService scenicSpotClassificationService; // 景点分类和标签绑定业务服务。

  /**
   * 查询景点当前分类。
   * GET /api/admin/scenic-spots/{id}/category
   */
  @GetMapping("/{id}/category")
  public Result<ScenicCategory> getCategory(@PathVariable Long id) {
    return Result.success(
      scenicSpotClassificationService.getCategory(id)
    );
  }

  /**
   * 查询景点当前标签。
   * GET /api/admin/scenic-spots/{id}/tags
   */
  @GetMapping("/{id}/tags")
  public Result<List<ScenicTag>> getTags(@PathVariable Long id) {
    return Result.success(
      scenicSpotClassificationService.getTags(id)
    );
  }

  /**
   * 重新设置景点分类。
   * 一个景点最多绑定一个分类，categoryId 为 null 时解除绑定。
   * PUT /api/admin/scenic-spots/{id}/category
   */
  @PutMapping("/{id}/category")
  public Result<Void> replaceCategory(
    @PathVariable Long id,
    @Valid @RequestBody ScenicSpotCategoryRequest request
  ) {
    scenicSpotClassificationService.replaceCategory(id, request.categoryId());
    return Result.success();
  }

  /**
   * 重新设置景点标签。
   * 一个景点可以有多个标签。
   * 传入空数组表示清空全部标签。
   * PUT /api/admin/scenic-spots/{id}/tags
   */
  @PutMapping("/{id}/tags")
  public Result<Void> replaceTags(
    @PathVariable Long id,
    @Valid @RequestBody ScenicSpotTagsRequest request
  ) {
    scenicSpotClassificationService.replaceTags(id, request.tagIds());
    return Result.success();
  }
}
