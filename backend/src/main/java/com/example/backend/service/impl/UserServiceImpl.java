package com.example.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.backend.common.PageResult;
import com.example.backend.common.PaginationSupport;
import com.example.backend.service.AvatarStorageService;
import com.example.backend.service.AiConversationStore;
import com.example.backend.service.UserService;
import com.example.backend.util.TextNormalizer;
import com.example.backend.dto.*;
import com.example.backend.entity.AppUser;
import com.example.backend.entity.TravelPlan;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.AppUserMapper;
import com.example.backend.mapper.TravelPlanMapper;
import com.example.backend.vo.LoginVO;
import com.example.backend.vo.UserInfoVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * 用户业务服务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {
  private final AppUserMapper appUserMapper; // 用户Mapper。
  private final TravelPlanMapper travelPlanMapper; // 旅行计划Mapper。
  private final PasswordEncoder passwordEncoder; // 密码编码器，用于密码加密和验证
  private final JwtEncoder jwtEncoder; // JWT编码器，用于生成JWT令牌
  private final AvatarStorageService avatarStorageService; // 头像存储服务，用于头像上传和下载
  private final AiConversationStore conversationStore; // 删除用户提交后清理临时对话。

  @Transactional
  @Override
  public UserInfoVO register(RegisterRequest request) {
    String username = TextNormalizer.trimToNull(request.username());

    // 注册前检查用户名是否已经存在。
    AppUser existingUser = appUserMapper.selectOne(
      Wrappers.<AppUser>lambdaQuery()
        .eq(AppUser::getUsername, username)
    );

    if (existingUser != null) {
      throw new BusinessException(HttpStatus.CONFLICT, "用户名已存在");      // 明确表示用户名冲突，由全局异常处理返回 409。
    }

    // 创建用户对象并设置属性。
    AppUser user = new AppUser();
    user.setUsername(username);
    user.setNickname(TextNormalizer.trimToNull(request.nickname()));
    user.setPasswordHash(passwordEncoder.encode(request.password()));// 只保存密码哈希，不保存用户输入的明文密码。
    user.setRole("USER"); // 普通注册固定为 USER，不能由请求参数指定 ADMIN。
    user.setStatus("ACTIVE");

    appUserMapper.insert(user);

    return UserInfoVO.from(user);    // 返回安全响应对象，不包含 passwordHash。
  }

  @Override
  public LoginVO login(LoginRequest request) {
    String username = TextNormalizer.trimToNull(request.username());

    // 根据用户名查询用户。
    AppUser user = appUserMapper.selectOne(
      Wrappers.<AppUser>lambdaQuery()
        .eq(AppUser::getUsername, username)
    );

    // 用户名不存在与密码错误保持相同的状态码和提示。
    if (user == null) {
      throw new BusinessException(HttpStatus.CONFLICT, "用户名或密码错误");
    }

    // 禁用用户登录规则。
    if (!"ACTIVE".equals(user.getStatus())) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "用户已被禁用");
    }

    // 使用密码编码器比较输入密码和数据库哈希。
    if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
      throw new BusinessException(HttpStatus.CONFLICT, "用户名或密码错误");
    }

    Instant now = Instant.now();

    JwtClaimsSet claims = JwtClaimsSet.builder()
      .issuer("travel-api")
      .issuedAt(now)
      .expiresAt(now.plus(2, ChronoUnit.HOURS))
      .subject(user.getUsername())
      .claim("role", user.getRole())
      .build();

    String token = jwtEncoder.encode(
      JwtEncoderParameters.from(
        JwsHeader
          .with(MacAlgorithm.HS256)
          .build(),
        claims
      )
    ).getTokenValue();

    return new LoginVO(token, UserInfoVO.from(user));
  }

  @Override
  public UserInfoVO getCurrentUser(String username) {
    AppUser user = getCurrentUserEntity(username);
    return UserInfoVO.from(user);
  }

  @Transactional
  @Override
  public UserInfoVO updateAvatar(String username, MultipartFile file) {
    AppUser user = getCurrentUserEntity(username);
    String oldAvatarUrl = user.getAvatarUrl();    // 保留读取时的头像地址，用于检查上传时头像是否被其他请求修改。
    String avatarUrl = avatarStorageService.upload(file);

    registerAvatarCleanup(user.getId(), oldAvatarUrl, avatarUrl);   // 必须在更新数据库之前注册，才能处理更新或提交失败。

    // 只有头像仍与读取时一致，才允许替换；同时只更新头像字段。
    int updatedRows = appUserMapper.update(
      null,
      Wrappers.<AppUser>lambdaUpdate()
        .eq(AppUser::getId, user.getId())
        .isNull(oldAvatarUrl == null, AppUser::getAvatarUrl)
        .eq(oldAvatarUrl != null, AppUser::getAvatarUrl, oldAvatarUrl)
        .set(AppUser::getAvatarUrl, avatarUrl)
    );

    if (updatedRows != 1) {
      // 抛出异常使事务回滚，由回调清理本次新文件。
      throw new BusinessException(
        HttpStatus.CONFLICT,
        "头像已发生变化或用户已不存在，请刷新后重试"
      );
    }

    user.setAvatarUrl(avatarUrl);    // 同步本次响应中的头像地址。

    return UserInfoVO.from(user);
  }

  @Transactional
  @Override
  public UserInfoVO updateProfile(String username, UserProfileRequest request) {
    AppUser user = getCurrentUserEntity(username);

    user.setNickname(TextNormalizer.trimToNull(request.nickname()));
    user.setEmail(TextNormalizer.trimToNull(request.email()));
    user.setBio(TextNormalizer.trimToNull(request.bio()));

    // 单独构造资料更新对象，避免写回旧头像、密码、角色和状态。
    AppUser profileUpdate = new AppUser();
    profileUpdate.setId(user.getId());
    profileUpdate.setNickname(user.getNickname());
    profileUpdate.setEmail(user.getEmail());
    profileUpdate.setBio(user.getBio());

    appUserMapper.updateById(profileUpdate);

    return UserInfoVO.from(user);
  }

  @Transactional
  @Override
  public void changePassword(String username, ChangePasswordRequest request) {
    AppUser user = getCurrentUserEntity(username);

    // 先验证旧密码，防止用户在已登录状态下被直接替换密码。
    if (!passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "旧密码不正确");
    }

    // 两次新密码必须完全一致。
    if (!request.newPassword().equals(request.confirmPassword())) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "两次新密码不一致");
    }

    user.setPasswordHash(passwordEncoder.encode(request.newPassword()));    // 只保存新密码的密码哈希。

    // 修改密码只更新密码哈希，避免覆盖同时修改的头像、资料或状态。
    AppUser passwordUpdate = new AppUser();
    passwordUpdate.setId(user.getId());
    passwordUpdate.setPasswordHash(user.getPasswordHash());

    appUserMapper.updateById(passwordUpdate);
  }

  @Override
  public PageResult<UserInfoVO> listUsers(long page, long pageSize, String keyword) {
    PaginationSupport.validate(page, pageSize);// 在查询或筛选前校验，避免非法分页参数进入数据访问层。
    LambdaQueryWrapper<AppUser> wrapper = new LambdaQueryWrapper<>();
    wrapper.eq(AppUser::getRole, "USER"); // 只查询普通用户，不查询管理员。

    String normalizedKeyword = TextNormalizer.trimToNull(keyword);
    if (normalizedKeyword != null) {
      wrapper.like(AppUser::getUsername, normalizedKeyword);
    }

    wrapper.orderByAsc(AppUser::getId);

    Page<AppUser> userPage = new Page<>(page, pageSize);
    Page<AppUser> result = appUserMapper.selectPage(userPage, wrapper);

    Page<UserInfoVO> responsePage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
    responsePage.setRecords(
      result.getRecords()
        .stream()
        .map(UserInfoVO::from)
        .toList()
    );

    return PageResult.from(responsePage);
  }

  @Override
  public UserInfoVO getUserForAdmin(Long id) {
    AppUser user = findUserByIdOrThrow(id);

    if ("ADMIN".equals(user.getRole())) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "不能查看管理员账号");
    }

    return UserInfoVO.from(user);
  }

  @Transactional
  @Override
  public UserInfoVO updateUserStatus(Long id, AdminUserStatusRequest request) {
    AppUser user = findUserByIdOrThrow(id);

    if ("ADMIN".equals(user.getRole())) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "不能修改管理员账号");
    }

    // 原来的状态更新和响应逻辑。
    user.setStatus(request.status());

    // 管理员修改用户状态时，只更新状态字段。
    AppUser statusUpdate = new AppUser();
    statusUpdate.setId(user.getId());
    statusUpdate.setStatus(user.getStatus());

    appUserMapper.updateById(statusUpdate);

    return UserInfoVO.from(user);
  }

  @Transactional
  @Override
  public void deleteUser(Long id, String operatorUsername) {
    AppUser user = findUserByIdOrThrow(id);

    if ("ADMIN".equals(user.getRole())) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "不能删除管理员账号");
    }

    if (user.getUsername().equals(operatorUsername)) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "不能删除当前登录账号");
    }

    // 删除用户前保留头像地址，供事务提交后使用。
    String avatarUrl = user.getAvatarUrl();

    // 删除旅游计划，由数据库级联删除每日安排和行程项目。
    travelPlanMapper.delete(
      Wrappers.<TravelPlan>lambdaQuery()
        .eq(TravelPlan::getUserId, id)
    );

    int deletedRows = appUserMapper.deleteById(id);

    if (deletedRows != 1) {
      throw new IllegalStateException("用户删除失败");
    }

    // Redis 和文件不参与数据库事务，只在提交后清理；回滚时保留原数据。
    TransactionSynchronizationManager.registerSynchronization(
      new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          try {
            conversationStore.deleteAllForUser(id);
          } catch (Exception exception) {
            // 删除用户已提交，不返回误导性的删除失败；残留对话仍有 TTL。
            log.error("用户已删除，但 AI 对话清理失败：userId={}", id, exception);
          }

          // 两项清理独立执行，Redis 不可用不能阻止头像清理。
          if (avatarUrl != null && !avatarUrl.isBlank()) {
            try {
              avatarStorageService.deleteAvatar(avatarUrl);
            } catch (Exception exception) {
              log.error("用户已删除，但头像清理失败：userId={}, avatarUrl={}", id, avatarUrl, exception);
            }
          }
        }
      }
    );
  }

  @Override
  public AppUser getCurrentUserEntity(String username) {
    AppUser user = appUserMapper.selectOne(
      Wrappers.<AppUser>lambdaQuery()
        .eq(AppUser::getUsername, username)
    );

    if (user == null) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "用户不存在");
    }

    if (!"ACTIVE".equals(user.getStatus())) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "用户已被禁用");
    }

    return user;
  }

  @Override
  public AppUser findUserByIdOrThrow(Long id) {
    AppUser user = appUserMapper.selectById(id);

    if (user == null) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "用户不存在");
    }

    return user;
  }

  /**
   * 注册头像替换后的文件清理：
   * 提交成功清理旧文件，明确回滚清理新文件，结果未知时保留文件。
   */
  private void registerAvatarCleanup(Long userId, String oldAvatarUrl, String avatarUrl) {
    // 在更新数据库之前注册回调，数据库更新或提交失败时也能处理。
    TransactionSynchronizationManager.registerSynchronization(
      new TransactionSynchronization() {
        @Override
        public void afterCompletion(int status) {
          if (status == STATUS_ROLLED_BACK) {
            // 数据库明确回滚，新头像未生效；旧头像仍保留。
            try {
              avatarStorageService.deleteAvatar(avatarUrl);
            } catch (Exception exception) {
              // 清理失败不能覆盖原来的数据库异常，记录后供排查。
              log.error(
                "头像更新回滚，但新文件清理失败：userId={}, avatarUrl={}",
                userId, avatarUrl, exception
              );
            }
          } else if (status == STATUS_UNKNOWN) {
            // 提交结果不确定时，不能误删可能已经生效的新头像。
            log.error(
              "头像更新事务结果未知，需核查文件引用：userId={}, avatarUrl={}",
              userId, avatarUrl
            );
          }
        }

        @Override
        public void afterCommit() {
          // 数据库已提交，新头像地址已生效，此时才清理旧头像。
          if (!TextNormalizer.hasEffectiveText(oldAvatarUrl)
            || Objects.equals(oldAvatarUrl, avatarUrl)) {
            return;
          }

          try {
            avatarStorageService.deleteAvatar(oldAvatarUrl);
          } catch (Exception exception) {
            // 头像更新已经成功，旧文件清理失败只记录日志，不向前端报更新失败。
            log.error(
              "头像更新成功，但旧文件清理失败：userId={}, avatarUrl={}",
              userId, oldAvatarUrl, exception
            );
          }
        }
      }
    );
  }
}
