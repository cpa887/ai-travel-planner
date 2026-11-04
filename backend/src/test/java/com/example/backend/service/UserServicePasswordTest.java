package com.example.backend.service;

import com.example.backend.service.impl.UserServiceImpl;

import com.example.backend.dto.ChangePasswordRequest;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServicePasswordTest {

  @Mock
  private AppUserMapper userMapper;

  @Mock
  private PasswordEncoder passwordEncoder;

  @InjectMocks
  private UserServiceImpl userService;

  @Test
  void wrongOldPasswordDoesNotUpdateUser() {
    AppUser user = new AppUser();
    user.setId(7L);
    user.setStatus("ACTIVE");
    user.setPasswordHash("mock-old-hash");

    when(userMapper.selectOne(any())).thenReturn(user);
    when(passwordEncoder.matches("wrong-old-password", "mock-old-hash"))
      .thenReturn(false);

    ChangePasswordRequest request = new ChangePasswordRequest(
      "wrong-old-password", "new-password", "new-password"
    );

    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> userService.changePassword("user-a", request)
    );

    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    assertEquals("旧密码不正确", exception.getReason());

    // 旧密码错误时，不生成新哈希，也不能执行任何数据库更新。
    verify(passwordEncoder, never()).encode(any());
    verify(userMapper).selectOne(any());
    verifyNoMoreInteractions(userMapper);
    assertEquals("mock-old-hash", user.getPasswordHash());
  }

  @Test
  void mismatchedNewPasswordsDoNotUpdateUser() {
    AppUser user = new AppUser();
    user.setId(7L);
    user.setStatus("ACTIVE");
    user.setPasswordHash("mock-old-hash");

    when(userMapper.selectOne(any())).thenReturn(user);
    when(passwordEncoder.matches("old-password", "mock-old-hash"))
      .thenReturn(true);

    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> userService.changePassword(
        "user-a",
        new ChangePasswordRequest(
          "old-password", "new-password", "different-password"
        )
      )
    );

    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    assertEquals("两次新密码不一致", exception.getReason());

    // 确认密码不一致时，不生成新哈希或更新数据库。
    verify(passwordEncoder, never()).encode(any());
    verify(userMapper).selectOne(any());
    verifyNoMoreInteractions(userMapper);
  }

  @Test
  void successfulPasswordChangeOnlyWritesNewHash() {
    AppUser user = new AppUser();
    user.setId(7L);
    user.setStatus("ACTIVE");
    user.setRole("USER");
    user.setNickname("原昵称");
    user.setAvatarUrl("http://storage.test/old.png");
    user.setPasswordHash("mock-old-hash");

    when(userMapper.selectOne(any())).thenReturn(user);
    when(passwordEncoder.matches("old-password", "mock-old-hash"))
      .thenReturn(true);
    when(passwordEncoder.encode("new-password"))
      .thenReturn("mock-new-hash");
    when(userMapper.updateById(any(AppUser.class))).thenReturn(1);

    assertDoesNotThrow(() -> userService.changePassword(
      "user-a",
      new ChangePasswordRequest(
        "old-password", "new-password", "new-password"
      )
    ));

    // 检查实际写入对象：保存编码结果，不携带旧头像或其他用户字段。
    var captor = org.mockito.ArgumentCaptor.forClass(AppUser.class);
    verify(userMapper).updateById(captor.capture());

    AppUser update = captor.getValue();
    assertEquals(Long.valueOf(7L), update.getId());
    assertEquals("mock-new-hash", update.getPasswordHash());
    assertNull(update.getAvatarUrl());
    assertNull(update.getNickname());
    assertNull(update.getRole());
    assertNull(update.getStatus());

    verify(passwordEncoder).encode("new-password");
  }
}
