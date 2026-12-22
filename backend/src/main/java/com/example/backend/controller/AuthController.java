package com.example.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.example.backend.common.Result;
import com.example.backend.dto.LoginRequest;
import com.example.backend.dto.RegisterRequest;
import com.example.backend.service.UserService;
import com.example.backend.vo.LoginVO;
import com.example.backend.vo.UserInfoVO;

/**
 * 注册和登录相关接口。
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

  private final UserService userService; // 用户服务。

  /**
   * 注册普通用户。
   * POST /api/auth/register
   */
  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public Result<UserInfoVO> register(
    @Valid @RequestBody RegisterRequest request
  ) {
    UserInfoVO response = userService.register(request);
    return Result.success(response);
  }

  /**
   * 用户登录。
   * POST /api/auth/login
   */
  @PostMapping("/login")
  public Result<LoginVO> login(
    @Valid @RequestBody LoginRequest request
  ) {
    LoginVO response = userService.login(request);
    return Result.success(response);
  }
}
