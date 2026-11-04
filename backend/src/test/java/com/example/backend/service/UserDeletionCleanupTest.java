package com.example.backend.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.backend.entity.AppUser;
import com.example.backend.entity.TravelPlan;
import com.example.backend.mapper.AppUserMapper;
import com.example.backend.mapper.TravelPlanMapper;
import com.example.backend.service.impl.UserServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class UserDeletionCleanupTest {
  private AppUserMapper users;
  private AvatarStorageService avatars;
  private AiConversationStore conversations;
  private UserService service;
  private AppUser user;

  @BeforeEach
  void setup() {
    TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "delete-test"), TravelPlan.class);
    users = mock(AppUserMapper.class);
    avatars = mock(AvatarStorageService.class);
    conversations = mock(AiConversationStore.class);
    service = new UserServiceImpl(users, mock(TravelPlanMapper.class),
      mock(PasswordEncoder.class), mock(JwtEncoder.class), avatars, conversations);
    user = new AppUser();
    user.setId(1L);
    user.setUsername("ordinary-user");
    user.setRole("USER");
    when(users.selectById(1L)).thenReturn(user);
    when(users.deleteById(1L)).thenReturn(1);
    // 模拟事务通知；不操作真实数据库或 Redis。
    TransactionSynchronizationManager.initSynchronization();
  }

  @AfterEach
  void cleanup() {
    TransactionSynchronizationManager.clearSynchronization();
  }

  private void commit() {
    TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
  }

  @Test
  void noAvatarStillCleansConversationsOnlyAfterCommit() {
    service.deleteUser(1L, "operator");
    verifyNoInteractions(conversations, avatars);
    commit();
    verify(conversations).deleteAllForUser(1L);
    verifyNoInteractions(avatars);
  }

  @Test
  void rollbackKeepsConversationsAndAvatar() {
    user.setAvatarUrl("http://storage.test/avatar.png");
    service.deleteUser(1L, "operator");
    TransactionSynchronizationManager.getSynchronizations().forEach(
      callback -> callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
    verifyNoInteractions(conversations, avatars);
  }

  @Test
  void failedDatabaseDeleteDoesNotRegisterCleanup() {
    when(users.deleteById(1L)).thenReturn(0);
    assertThrows(IllegalStateException.class, () -> service.deleteUser(1L, "operator"));
    assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
    verifyNoInteractions(conversations, avatars);
  }

  @Test
  void redisFailureDoesNotStopAvatarCleanupOrReportDeletionFailure() {
    user.setAvatarUrl("http://storage.test/avatar.png");
    doThrow(new IllegalStateException("simulated Redis failure")).when(conversations).deleteAllForUser(1L);
    service.deleteUser(1L, "operator");
    assertDoesNotThrow(this::commit);
    verify(avatars).deleteAvatar(user.getAvatarUrl());
  }

  @Test
  void avatarFailureDoesNotUndoConversationCleanup() {
    user.setAvatarUrl("http://storage.test/avatar.png");
    doThrow(new IllegalStateException("simulated storage failure")).when(avatars).deleteAvatar(anyString());
    service.deleteUser(1L, "operator");
    assertDoesNotThrow(this::commit);
    verify(conversations).deleteAllForUser(1L);
  }
}
