package com.example.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.example.backend.common.PageResult;
import com.example.backend.common.PaginationSupport;
import com.example.backend.common.Result;
import com.example.backend.dto.AdminUserStatusRequest;
import com.example.backend.service.UserService;
import com.example.backend.vo.UserInfoVO;

/**
 * 管理员用户管理接口。
 * SecurityConfig 会自动要求 ADMIN 角色。
 */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

  private final UserService userService; // 用户服务。

  /**
   * 查询普通用户列表。
   * GET /api/admin/users?keyword=test
   */
  @GetMapping
  public Result<PageResult<UserInfoVO>> list(
    @RequestParam(defaultValue = PaginationSupport.DEFAULT_PAGE) long page,
    @RequestParam(defaultValue = PaginationSupport.ADMIN_PAGE_SIZE) long pageSize,
    @RequestParam(required = false) String keyword
  ) {
    return Result.success(
      userService.listUsers(page, pageSize, keyword)
    );
  }

  /**
   * 查看普通用户详情。
   * GET /api/admin/users/{id}
   */
  @GetMapping("/{id}")
  public Result<UserInfoVO> detail(
    @PathVariable Long id
  ) {
    return Result.success(
      userService.getUserForAdmin(id)
    );
  }

  /**
   * 启用或禁用普通用户。
   * PUT /api/admin/users/{id}/status
   */
  @PutMapping("/{id}/status")
  public Result<UserInfoVO> updateStatus(
    @PathVariable Long id,
    @Valid @RequestBody AdminUserStatusRequest request
  ) {
    return Result.success(
      userService.updateUserStatus(id, request)
    );
  }

  /**
   * 删除普通用户。
   * DELETE /api/admin/users/{id}
   */
  @DeleteMapping("/{id}")
  public Result<Void> delete(
    @PathVariable Long id,
    Authentication authentication
  ) {
    userService.deleteUser(id, authentication.getName());
    return Result.success();
  }
}
