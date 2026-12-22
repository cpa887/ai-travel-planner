package com.example.backend.service;

import org.springframework.web.multipart.MultipartFile;

import com.example.backend.common.PageResult;
import com.example.backend.dto.*;
import com.example.backend.entity.AppUser;
import com.example.backend.vo.LoginVO;
import com.example.backend.vo.UserInfoVO;

public interface UserService {

  /**
   * 注册普通用户。
   */
  UserInfoVO register(RegisterRequest request);

  /**
   * 用户登录。
   * 登录成功后签发一个无状态 JWT。
   */
  LoginVO login(LoginRequest request);

  /**
   * 个人中心。
   * 当前用户接口仍然从数据库读取最新状态，
   * 因此用户被禁用后，即使旧 JWT 尚未过期，也不能继续获取个人信息。
   */
  UserInfoVO getCurrentUser(String username);

  /**
   * 修改当前用户头像。
   */
  UserInfoVO updateAvatar(String username, MultipartFile file);

  /**
   * 修改当前登录用户的个人资料。
   * 用户名、角色和状态不从请求中读取，
   * 只能根据当前 JWT 中的用户名定位用户。
   */
  UserInfoVO updateProfile(String username, UserProfileRequest request);

  /**
   * 修改当前登录用户的密码。
   * 修改成功后，前端应清除旧 JWT 并要求用户重新登录。
   */
  void changePassword(String username, ChangePasswordRequest request);

  /**
   * 管理员查询用户列表。
   */
  PageResult<UserInfoVO> listUsers(long page, long pageSize, String keyword);

  /**
   * 管理员查看单个用户详情。
   */
  UserInfoVO getUserForAdmin(Long id);

  /**
   * 管理员启用或禁用用户。
   */
  UserInfoVO updateUserStatus(Long id, AdminUserStatusRequest request);

  /**
   * 删除普通用户及其旅游计划。
   * 数据库事务提交成功后，再清理 MinIO 头像。
   */
  void deleteUser(Long id, String operatorUsername);

  /**
   * 根据 JWT 中的用户名获取当前用户实体。
   */
  AppUser getCurrentUserEntity(String username);

  /**
   * 按 ID 查询用户，不存在时抛出 404 业务异常。
   */
  AppUser findUserByIdOrThrow(Long id);

}
