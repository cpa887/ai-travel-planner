package com.example.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import com.example.backend.common.PageResult;
import com.example.backend.common.PaginationSupport;
import com.example.backend.common.Result;
import com.example.backend.dto.ScenicCategoryRequest;
import com.example.backend.entity.ScenicCategory;
import com.example.backend.service.ScenicCategoryService;

/**
 * 管理员景点分类管理接口。
 * 所有接口路径都以 /api/admin 开头，
 */
@RestController
@RequestMapping("/api/admin/scenic-categories")
@RequiredArgsConstructor
public class AdminScenicCategoryController {
  private final ScenicCategoryService scenicCategoryService; // 景点分类业务服务。

  /**
   * 新增分类。
   * POST /api/admin/scenic-categories
   */
  @PostMapping
  public Result<ScenicCategory> create(
    @Valid @RequestBody ScenicCategoryRequest request
  ) {
    return Result.success(
      scenicCategoryService.create(request)
    );
  }

  /**
   * 分页查询分类，支持按名称筛选。
   * GET /api/admin/scenic-categories
   */
  @GetMapping
  public Result<PageResult<ScenicCategory>> list(
    @RequestParam(defaultValue = PaginationSupport.DEFAULT_PAGE) long page,
    @RequestParam(defaultValue = PaginationSupport.ADMIN_PAGE_SIZE) long pageSize,
    @RequestParam(required = false) String name
  ) {
    return Result.success(
      scenicCategoryService.listForAdmin(page, pageSize, name)
    );
  }

  /**
   * 修改分类。
   * PUT /api/admin/scenic-categories/{id}
   */
  @PutMapping("/{id}")
  public Result<ScenicCategory> update(
    @PathVariable Long id,
    @Valid @RequestBody ScenicCategoryRequest request
  ) {
    return Result.success(
      scenicCategoryService.update(id, request)
    );
  }

  /**
   * 删除分类。
   * DELETE /api/admin/scenic-categories/{id}
   */
  @DeleteMapping("/{id}")
  public Result<Void> delete(@PathVariable Long id) {
    scenicCategoryService.delete(id);
    return Result.success();
  }
}
