package com.example.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.example.backend.common.Result;
import com.example.backend.dto.ChangePasswordRequest;
import com.example.backend.dto.UserProfileRequest;
import com.example.backend.service.UserService;
import com.example.backend.vo.UserInfoVO;

/**
 * 当前登录用户相关接口。
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

  private final UserService userService; // 当前用户服务。

  /**
   * 获取当前登录用户信息。
   * GET /api/users/me
   */
  @GetMapping("/me")
  public Result<UserInfoVO> currentUser(Authentication authentication) {
    return Result.success(userService.getCurrentUser(authentication.getName()));
  }

  /**
   * 上传当前用户头像。
   * POST /api/users/me/avatar
   * 请求类型：multipart/form-data
   * 文件字段名：file
   */
  @PostMapping("/me/avatar")
  public Result<UserInfoVO> updateAvatar(
    Authentication authentication,
    @RequestParam("file") MultipartFile file
  ) {
    return Result.success(userService.updateAvatar(authentication.getName(), file));
  }

  /**
   * 修改当前登录用户的个人资料。
   * PUT /api/users/me/profile
   */
  @PutMapping("/me/profile")
  public Result<UserInfoVO> updateProfile(
    Authentication authentication,
    @Valid @RequestBody UserProfileRequest request
  ) {
    return Result.success(userService.updateProfile(authentication.getName(), request));
  }

  /**
   * 修改当前登录用户密码。
   * PUT /api/users/me/password
   */
  @PutMapping("/me/password")
  public Result<Void> changePassword(
    Authentication authentication,
    @Valid @RequestBody ChangePasswordRequest request
  ) {
    userService.changePassword(authentication.getName(), request);
    return Result.success();
  }
}
