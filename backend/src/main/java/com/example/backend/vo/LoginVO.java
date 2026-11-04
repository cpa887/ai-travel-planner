package com.example.backend.vo;

/**
 * 登录成功后的响应。
 */
public record LoginVO(
  String token, // JWT 访问令牌。
  UserInfoVO user // 当前登录用户信息。
) {
}
