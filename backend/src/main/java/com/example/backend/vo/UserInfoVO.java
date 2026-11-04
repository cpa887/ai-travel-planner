package com.example.backend.vo;

import com.example.backend.entity.AppUser;

/**
 * 返回给前端的用户信息。
 */
public record UserInfoVO(
  Long id, // 主键
  String username, // 用户名
  String nickname, // 昵称
  String email, // 邮箱
  String avatarUrl, // 头像 URL
  String bio, // 个人简介
  String role, // 角色
  String status // 状态
) {

  /**
   * 把数据库实体转换成安全的接口响应对象。
   */
  public static UserInfoVO from(AppUser user) {
    return new UserInfoVO(
      user.getId(),
      user.getUsername(),
      user.getNickname(),
      user.getEmail(),
      user.getAvatarUrl(),
      user.getBio(),
      user.getRole(),
      user.getStatus()
    );
  }
}
