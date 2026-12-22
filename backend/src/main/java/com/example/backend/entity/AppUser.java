package com.example.backend.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 用户实体。
 * 对应数据库中的 app_user 表。
 */
@Data
@TableName("app_user")
public class AppUser {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id; // 用户主键。
  private String username; // 登录用户名，数据库中要求唯一。
  private String passwordHash; // 使用 Spring Security PasswordEncoder 编码后的密码哈希。
  private String nickname; // 用户显示昵称。
  private String role; // 用户角色：USER 或 ADMIN。
  private String status; // 用户状态：ACTIVE 或 DISABLED。
  private LocalDateTime createdAt; // 用户创建时间。
  private String email; // 用户邮箱，可以为空。
  private String avatarUrl; // MinIO 头像地址或对象标识，可以为空。
  private String bio; // 个人简介，可以为空。
}
