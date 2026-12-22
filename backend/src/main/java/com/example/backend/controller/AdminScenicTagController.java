package com.example.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import com.example.backend.common.PageResult;
import com.example.backend.common.PaginationSupport;
import com.example.backend.common.Result;
import com.example.backend.dto.ScenicTagRequest;
import com.example.backend.entity.ScenicTag;
import com.example.backend.service.ScenicTagService;

/**
 * 管理员景点标签管理接口。
 * 所有接口都以 /api/admin 开头，
 * 会自动受到 SecurityConfig 中 ADMIN 角色的保护。
 */
@RestController
@RequestMapping("/api/admin/scenic-tags")
@RequiredArgsConstructor
public class AdminScenicTagController {
  private final ScenicTagService scenicTagService; // 景点标签业务服务

  /**
   * 新增标签。
   * POST /api/admin/scenic-tags
   */
  @PostMapping
  public Result<ScenicTag> create(
    @Valid @RequestBody ScenicTagRequest request
  ) {
    return Result.success(
      scenicTagService.create(request)
    );
  }

  /**
   * 分页查询标签，支持按名称筛选。
   * GET /api/admin/scenic-tags
   */
  @GetMapping
  public Result<PageResult<ScenicTag>> list(
    @RequestParam(defaultValue = PaginationSupport.DEFAULT_PAGE) long page,
    @RequestParam(defaultValue = PaginationSupport.ADMIN_PAGE_SIZE) long pageSize,
    @RequestParam(required = false) String name
  ) {
    return Result.success(
      scenicTagService.listForAdmin(page, pageSize, name)
    );
  }

  /**
   * 修改标签。
   * PUT /api/admin/scenic-tags/{id}
   */
  @PutMapping("/{id}")
  public Result<ScenicTag> update(
    @PathVariable Long id,
    @Valid @RequestBody ScenicTagRequest request
  ) {
    return Result.success(
      scenicTagService.update(id, request)
    );
  }

  /**
   * 删除标签。
   * 如果标签正在被景点使用，Service 会返回 409 Conflict。
   * DELETE /api/admin/scenic-tags/{id}
   */
  @DeleteMapping("/{id}")
  public Result<Void> delete(@PathVariable Long id) {
    scenicTagService.delete(id);
    return Result.success();
  }
}
