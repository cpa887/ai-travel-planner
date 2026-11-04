package com.example.backend.service;

import com.example.backend.service.impl.UserServiceImpl;

import com.example.backend.dto.LoginRequest;
import com.example.backend.entity.AppUser;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.AppUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceLoginTest {

  @Mock
  private AppUserMapper userMapper;

  @Mock
  private PasswordEncoder passwordEncoder;

  @Mock
  private JwtEncoder jwtEncoder;

  @InjectMocks
  private UserServiceImpl userService;

  @Test
  void unknownUsernameReturnsConflict() {
    // 模拟用户名不存在，不查询真实数据库。
    when(userMapper.selectOne(any())).thenReturn(null);

    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> userService.login(
        new LoginRequest("missing-user", "test-password")
      )
    );

    assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    assertEquals("用户名或密码错误", exception.getReason());

    // 用户不存在时不能签发 Token。
    verifyNoInteractions(passwordEncoder, jwtEncoder);
  }

  @Test
  void wrongPasswordReturnsConflict() {
    AppUser user = new AppUser();
    user.setUsername("login-test");
    user.setStatus("ACTIVE");
    user.setPasswordHash("mock-password-hash");

    when(userMapper.selectOne(any())).thenReturn(user);

    // 模拟密码不匹配，不使用真实密码或哈希。
    when(passwordEncoder.matches("wrong-password", "mock-password-hash"))
      .thenReturn(false);

    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> userService.login(
        new LoginRequest("login-test", "wrong-password")
      )
    );

    assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    assertEquals("用户名或密码错误", exception.getReason());

    verify(passwordEncoder).matches("wrong-password", "mock-password-hash");
    verifyNoInteractions(jwtEncoder);
  }

  @Test
  void disabledUserReturnsForbidden() {
    AppUser user = new AppUser();
    user.setUsername("disabled-user");
    user.setStatus("DISABLED");
    user.setPasswordHash("mock-password-hash");

    when(userMapper.selectOne(any())).thenReturn(user);

    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> userService.login(
        new LoginRequest("disabled-user", "test-password")
      )
    );

    assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
    assertEquals("用户已被禁用", exception.getReason());

    // 保留现有规则：先检查禁用状态，不继续验证密码或签发 Token。
    verifyNoInteractions(passwordEncoder, jwtEncoder);
  }
}
