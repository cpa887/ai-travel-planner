package com.example.backend.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.backend.entity.AppUser;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.AppUserMapper;
import com.example.backend.mapper.TravelPlanMapper;
import com.example.backend.service.impl.UserServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UserServiceAvatarTest {

  @Test
  void rollbackDeletesNewAvatarAndKeepsOldAvatar() {
    // 只初始化字段映射，供 Lambda 更新条件使用，不连接数据库。
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), ""),
      AppUser.class
    );

    AppUserMapper userMapper = mock(AppUserMapper.class);
    AvatarStorageService storage = mock(AvatarStorageService.class);
    MultipartFile file = mock(MultipartFile.class);

    UserService service = new UserServiceImpl(
      userMapper,
      mock(TravelPlanMapper.class),
      mock(PasswordEncoder.class),
      mock(JwtEncoder.class),
      storage,
      mock(AiConversationStore.class)
    );

    String oldUrl = "http://storage.test/assets/avatars/old.png";
    String newUrl = "http://storage.test/assets/avatars/new.png";

    AppUser user = new AppUser();
    user.setId(1L);
    user.setUsername("avatar-test");
    user.setStatus("ACTIVE");
    user.setAvatarUrl(oldUrl);

    when(userMapper.selectOne(any())).thenReturn(user);
    when(storage.upload(file)).thenReturn(newUrl);

    // 模拟上传成功，但随后数据库更新失败。
    IllegalStateException databaseFailure =
      new IllegalStateException("模拟数据库更新失败");
    when(userMapper.update(isNull(), any())).thenThrow(databaseFailure);

    // 手动建立回调环境，不启动 Spring，也不创建真实数据库事务。
    TransactionSynchronizationManager.initSynchronization();
    try {
      IllegalStateException thrown = assertThrows(
        IllegalStateException.class,
        () -> service.updateAvatar("avatar-test", file)
      );
      assertSame(databaseFailure, thrown);

      // 事务结果尚未确定，任何头像都不应该提前删除。
      verify(storage, never()).deleteAvatar(anyString());

      var callbacks =
        TransactionSynchronizationManager.getSynchronizations();
      assertFalse(callbacks.isEmpty(), "应注册事务清理回调");

      // 模拟事务管理器通知：数据库已明确回滚。
      for (TransactionSynchronization callback : callbacks) {
        callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
      }

      verify(storage).deleteAvatar(newUrl);
      verify(storage, never()).deleteAvatar(oldUrl);
      assertEquals(oldUrl, user.getAvatarUrl());
    } finally {
      // 清理当前线程的回调状态，避免影响其他测试。
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void commitDeletesOldAvatarAndKeepsNewAvatar() {
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), ""),
      AppUser.class
    );

    AppUserMapper userMapper = mock(AppUserMapper.class);
    AvatarStorageService storage = mock(AvatarStorageService.class);
    MultipartFile file = mock(MultipartFile.class);

    UserService service = new UserServiceImpl(
      userMapper,
      mock(TravelPlanMapper.class),
      mock(PasswordEncoder.class),
      mock(JwtEncoder.class),
      storage,
      mock(AiConversationStore.class)
    );

    String oldUrl = "http://storage.test/assets/avatars/old.png";
    String newUrl = "http://storage.test/assets/avatars/new.png";

    AppUser user = new AppUser();
    user.setId(1L);
    user.setUsername("avatar-test");
    user.setStatus("ACTIVE");
    user.setAvatarUrl(oldUrl);

    when(userMapper.selectOne(any())).thenReturn(user);
    when(storage.upload(file)).thenReturn(newUrl);
    when(userMapper.update(isNull(), any())).thenReturn(1);

    TransactionSynchronizationManager.initSynchronization();
    try {
      var response = service.updateAvatar("avatar-test", file);
      assertEquals(newUrl, response.avatarUrl());

      // 数据库更新方法返回，不代表事务已提交，不能提前删除旧头像。
      verify(storage, never()).deleteAvatar(anyString());

      var callbacks =
        TransactionSynchronizationManager.getSynchronizations();
      assertFalse(callbacks.isEmpty(), "应注册事务清理回调");

      // 模拟事务提交成功，以及随后完成通知的正常执行顺序。
      for (TransactionSynchronization callback : callbacks) {
        callback.afterCommit();
      }
      for (TransactionSynchronization callback : callbacks) {
        callback.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
      }

      verify(storage).deleteAvatar(oldUrl);
      verify(storage, never()).deleteAvatar(newUrl);
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void unknownTransactionOutcomeKeepsBothAvatars() {
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), ""),
      AppUser.class
    );

    AppUserMapper userMapper = mock(AppUserMapper.class);
    AvatarStorageService storage = mock(AvatarStorageService.class);
    MultipartFile file = mock(MultipartFile.class);

    UserService service = new UserServiceImpl(
      userMapper,
      mock(TravelPlanMapper.class),
      mock(PasswordEncoder.class),
      mock(JwtEncoder.class),
      storage,
      mock(AiConversationStore.class)
    );

    String oldUrl = "http://storage.test/assets/avatars/old.png";
    String newUrl = "http://storage.test/assets/avatars/new.png";

    AppUser user = new AppUser();
    user.setId(1L);
    user.setUsername("avatar-test");
    user.setStatus("ACTIVE");
    user.setAvatarUrl(oldUrl);

    when(userMapper.selectOne(any())).thenReturn(user);
    when(storage.upload(file)).thenReturn(newUrl);
    when(userMapper.update(isNull(), any())).thenReturn(1);

    TransactionSynchronizationManager.initSynchronization();
    try {
      var response = service.updateAvatar("avatar-test", file);
      assertEquals(newUrl, response.avatarUrl());

      // 数据库更新方法返回，不代表事务已提交，不能提前删除旧头像。
      verify(storage, never()).deleteAvatar(anyString());

      var callbacks =
        TransactionSynchronizationManager.getSynchronizations();
      assertFalse(callbacks.isEmpty(), "应注册事务清理回调");

      // 模拟无法确定事务是否提交成功；此时不调用 afterCommit。
      for (TransactionSynchronization callback : callbacks) {
        callback.afterCompletion(TransactionSynchronization.STATUS_UNKNOWN);
      }

      // 新旧头像都可能被使用，因此都不能删除。
      verify(storage, never()).deleteAvatar(anyString());
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void uploadFailureKeepsOldAvatarAndDoesNotUpdateDatabase() {
    AppUserMapper userMapper = mock(AppUserMapper.class);
    AvatarStorageService storage = mock(AvatarStorageService.class);
    MultipartFile file = mock(MultipartFile.class);

    UserService service = new UserServiceImpl(
      userMapper,
      mock(TravelPlanMapper.class),
      mock(PasswordEncoder.class),
      mock(JwtEncoder.class),
      storage,
      mock(AiConversationStore.class)
    );

    String oldUrl = "http://storage.test/assets/avatars/old.png";

    AppUser user = new AppUser();
    user.setId(1L);
    user.setUsername("avatar-test");
    user.setStatus("ACTIVE");
    user.setAvatarUrl(oldUrl);

    when(userMapper.selectOne(any())).thenReturn(user);

    // 模拟文件服务上传失败，不访问真实 MinIO。
    IllegalStateException uploadFailure =
      new IllegalStateException("模拟头像上传失败");
    when(storage.upload(file)).thenThrow(uploadFailure);

    TransactionSynchronizationManager.initSynchronization();
    try {
      IllegalStateException thrown = assertThrows(
        IllegalStateException.class,
        () -> service.updateAvatar("avatar-test", file)
      );
      assertSame(uploadFailure, thrown);

      // 上传失败后应立即退出，不写入数据库，也不删除旧头像。
      verify(userMapper, never()).update(any(), any());
      verify(userMapper, never()).updateById(any(AppUser.class));
      verify(storage, never()).deleteAvatar(anyString());
      assertEquals(oldUrl, user.getAvatarUrl());

      // 没有取得新文件地址，不应注册后续替换清理回调。
      assertTrue(
        TransactionSynchronizationManager.getSynchronizations().isEmpty()
      );
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void oldAvatarCleanupFailureDoesNotFailCommittedUpdate() {
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), ""),
      AppUser.class
    );

    AppUserMapper userMapper = mock(AppUserMapper.class);
    AvatarStorageService storage = mock(AvatarStorageService.class);
    MultipartFile file = mock(MultipartFile.class);

    UserService service = new UserServiceImpl(
      userMapper,
      mock(TravelPlanMapper.class),
      mock(PasswordEncoder.class),
      mock(JwtEncoder.class),
      storage,
      mock(AiConversationStore.class)
    );

    String oldUrl = "http://storage.test/assets/avatars/old.png";
    String newUrl = "http://storage.test/assets/avatars/new.png";

    AppUser user = new AppUser();
    user.setId(1L);
    user.setUsername("avatar-test");
    user.setStatus("ACTIVE");
    user.setAvatarUrl(oldUrl);

    when(userMapper.selectOne(any())).thenReturn(user);
    when(storage.upload(file)).thenReturn(newUrl);
    when(userMapper.update(isNull(), any())).thenReturn(1);

    // 模拟数据库更新成功，但 MinIO 删除旧文件失败。
    doThrow(new IllegalStateException("模拟旧头像删除失败"))
      .when(storage).deleteAvatar(oldUrl);

    TransactionSynchronizationManager.initSynchronization();
    try {
      var response = service.updateAvatar("avatar-test", file);
      assertEquals(newUrl, response.avatarUrl());

      // 数据库更新方法返回，不代表事务已提交，不能提前删除旧头像。
      verify(storage, never()).deleteAvatar(anyString());

      var callbacks =
        TransactionSynchronizationManager.getSynchronizations();
      assertFalse(callbacks.isEmpty(), "应注册事务清理回调");

      // 模拟事务提交成功，以及随后完成通知的正常执行顺序。
      for (TransactionSynchronization callback : callbacks) {
        // 数据库已提交，清理失败应记录日志，不能再向外抛出异常。
        assertDoesNotThrow(() -> callback.afterCommit());
      }
      for (TransactionSynchronization callback : callbacks) {
        callback.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
      }

      verify(storage).deleteAvatar(oldUrl);
      verify(storage, never()).deleteAvatar(newUrl);
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void rollbackCleanupFailurePreservesDatabaseError() {
    // 只初始化字段映射，供 Lambda 更新条件使用，不连接数据库。
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), ""),
      AppUser.class
    );

    AppUserMapper userMapper = mock(AppUserMapper.class);
    AvatarStorageService storage = mock(AvatarStorageService.class);
    MultipartFile file = mock(MultipartFile.class);

    UserService service = new UserServiceImpl(
      userMapper,
      mock(TravelPlanMapper.class),
      mock(PasswordEncoder.class),
      mock(JwtEncoder.class),
      storage,
      mock(AiConversationStore.class)
    );

    String oldUrl = "http://storage.test/assets/avatars/old.png";
    String newUrl = "http://storage.test/assets/avatars/new.png";

    AppUser user = new AppUser();
    user.setId(1L);
    user.setUsername("avatar-test");
    user.setStatus("ACTIVE");
    user.setAvatarUrl(oldUrl);

    when(userMapper.selectOne(any())).thenReturn(user);
    when(storage.upload(file)).thenReturn(newUrl);

    // 模拟回滚后的新文件删除失败。
    doThrow(new IllegalStateException("模拟新头像清理失败"))
      .when(storage).deleteAvatar(newUrl);

    // 模拟上传成功，但随后数据库更新失败。
    IllegalStateException databaseFailure =
      new IllegalStateException("模拟数据库更新失败");
    when(userMapper.update(isNull(), any())).thenThrow(databaseFailure);

    // 手动建立回调环境，不启动 Spring，也不创建真实数据库事务。
    TransactionSynchronizationManager.initSynchronization();
    try {
      IllegalStateException thrown = assertThrows(
        IllegalStateException.class,
        () -> service.updateAvatar("avatar-test", file)
      );
      assertSame(databaseFailure, thrown);

      // 事务结果尚未确定，任何头像都不应该提前删除。
      verify(storage, never()).deleteAvatar(anyString());

      var callbacks =
        TransactionSynchronizationManager.getSynchronizations();
      assertFalse(callbacks.isEmpty(), "应注册事务清理回调");

      // 模拟事务管理器通知：数据库已明确回滚。
      for (TransactionSynchronization callback : callbacks) {
        // 清理异常应被记录，不能从回调中继续抛出。
        assertDoesNotThrow(() ->
          callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK)
        );
      }

      verify(storage).deleteAvatar(newUrl);
      verify(storage, never()).deleteAvatar(oldUrl);
      assertEquals(oldUrl, user.getAvatarUrl());
    } finally {
      // 清理当前线程的回调状态，避免影响其他测试。
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void avatarConflictRollsBackAndDeletesNewAvatar() {
    // 只初始化字段映射，供 Lambda 更新条件使用，不连接数据库。
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), ""),
      AppUser.class
    );

    AppUserMapper userMapper = mock(AppUserMapper.class);
    AvatarStorageService storage = mock(AvatarStorageService.class);
    MultipartFile file = mock(MultipartFile.class);

    UserService service = new UserServiceImpl(
      userMapper,
      mock(TravelPlanMapper.class),
      mock(PasswordEncoder.class),
      mock(JwtEncoder.class),
      storage,
      mock(AiConversationStore.class)
    );

    String oldUrl = "http://storage.test/assets/avatars/old.png";
    String newUrl = "http://storage.test/assets/avatars/new.png";

    AppUser user = new AppUser();
    user.setId(1L);
    user.setUsername("avatar-test");
    user.setStatus("ACTIVE");
    user.setAvatarUrl(oldUrl);

    when(userMapper.selectOne(any())).thenReturn(user);
    when(storage.upload(file)).thenReturn(newUrl);

    // 模拟旧头像条件已不匹配，数据库没有更新任何记录。
    when(userMapper.update(isNull(), any())).thenReturn(0);

    // 手动建立回调环境，不启动 Spring，也不创建真实数据库事务。
    TransactionSynchronizationManager.initSynchronization();
    try {
      BusinessException thrown = assertThrows(
        BusinessException.class,
        () -> service.updateAvatar("avatar-test", file)
      );
      assertEquals(HttpStatus.CONFLICT, thrown.getStatusCode());
      assertEquals(
        "头像已发生变化或用户已不存在，请刷新后重试",
        thrown.getReason()
      );

      // 事务结果尚未确定，任何头像都不应该提前删除。
      verify(storage, never()).deleteAvatar(anyString());

      var callbacks =
        TransactionSynchronizationManager.getSynchronizations();
      assertFalse(callbacks.isEmpty(), "应注册事务清理回调");

      // 模拟事务管理器通知：数据库已明确回滚。
      for (TransactionSynchronization callback : callbacks) {
        callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
      }

      verify(storage).deleteAvatar(newUrl);
      verify(storage, never()).deleteAvatar(oldUrl);
      assertEquals(oldUrl, user.getAvatarUrl());
    } finally {
      // 清理当前线程的回调状态，避免影响其他测试。
      TransactionSynchronizationManager.clearSynchronization();
    }
  }
}
