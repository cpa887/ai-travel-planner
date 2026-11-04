package com.example.backend.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.backend.entity.AppUser;
import com.example.backend.entity.Favorite;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.FavoriteMapper;
import com.example.backend.mapper.ScenicSpotMapper;
import com.example.backend.service.impl.FavoriteServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FavoriteServiceTest {

  @ParameterizedTest
  @ValueSource(ints = {1, 0})
  void cancellationIsUserScopedAndAllowsMissingRecord(int deletedRows) {
    // 只初始化字段映射，不连接数据库。
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), ""),
      Favorite.class
    );

    FavoriteMapper favoriteMapper = mock(FavoriteMapper.class);
    UserService userService = mock(UserService.class);

    FavoriteService service = new FavoriteServiceImpl(
      favoriteMapper,
      mock(ScenicSpotMapper.class),
      mock(ScenicSpotQueryService.class),
      userService
    );

    AppUser currentUser = new AppUser();
    currentUser.setId(7L);
    when(userService.getCurrentUserEntity("user-a"))
      .thenReturn(currentUser);

    when(favoriteMapper.delete(any(LambdaQueryWrapper.class)))
      .thenAnswer(invocation -> {
        LambdaQueryWrapper<Favorite> query = invocation.getArgument(0);

        // 检查删除条件，防止取消其他用户对同一景点的收藏。
        String condition = query.getSqlSegment();
        for (var entry : query.getParamNameValuePairs().entrySet()) {
          condition = condition.replace(
            "#{ew.paramNameValuePairs." + entry.getKey() + "}",
            String.valueOf(entry.getValue())
          );
        }
        condition = condition.replace("(", "").replace(")", "")
          .replaceAll("\\s+", " ").trim();

        assertEquals("user_id = 7 AND scenic_spot_id = 99", condition);
        return deletedRows;
      });

    // 删除成功或记录已经不存在，都应正常完成。
    assertDoesNotThrow(() -> service.removeScenicSpot("user-a", 99L));
    verify(favoriteMapper).delete(any(LambdaQueryWrapper.class));
    verifyNoMoreInteractions(favoriteMapper);
  }

  @Test
  void existingFavoriteReturnsConflictWithoutInserting() {
    FavoriteMapper favoriteMapper = mock(FavoriteMapper.class);
    UserService userService = mock(UserService.class);
    ScenicSpotQueryService spotQuery = mock(ScenicSpotQueryService.class);

    FavoriteService service = new FavoriteServiceImpl(
      favoriteMapper,
      mock(ScenicSpotMapper.class),
      spotQuery,
      userService
    );

    AppUser currentUser = new AppUser();
    currentUser.setId(7L);
    when(userService.getCurrentUserEntity("user-a"))
      .thenReturn(currentUser);

    Favorite existing = new Favorite();
    existing.setUserId(7L);
    existing.setScenicSpotId(99L);
    when(favoriteMapper.selectOne(any())).thenReturn(existing);

    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> service.addScenicSpot("user-a", 99L)
    );

    assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    assertEquals("你已经收藏过这个景点", exception.getReason());

    // 保留上架检查；已有收藏不能再次插入。
    verify(spotQuery).findOnSaleByIdOrThrow(99L);
    verify(favoriteMapper).selectOne(any());
    verifyNoMoreInteractions(favoriteMapper);
  }

  @Test
  void duplicateKeyDuringInsertPropagates() {
    FavoriteMapper favoriteMapper = mock(FavoriteMapper.class);
    UserService userService = mock(UserService.class);
    ScenicSpotQueryService spotQuery = mock(ScenicSpotQueryService.class);

    FavoriteService service = new FavoriteServiceImpl(
      favoriteMapper,
      mock(ScenicSpotMapper.class),
      spotQuery,
      userService
    );

    AppUser currentUser = new AppUser();
    currentUser.setId(7L);
    when(userService.getCurrentUserEntity("user-a"))
      .thenReturn(currentUser);

    // 查询时尚未收藏，但另一个请求可能先完成插入。
    when(favoriteMapper.selectOne(any())).thenReturn(null);
    when(favoriteMapper.insert(any(Favorite.class)))
      .thenThrow(new DuplicateKeyException("模拟联合唯一约束冲突"));

    // Service 直接抛出重复键异常，HTTP 层由全局异常处理器统一处理。
    assertThrows(
      DuplicateKeyException.class,
      () -> service.addScenicSpot("user-a", 99L)
    );

    // 插入必须使用当前用户身份和目标景点。
    var captor = org.mockito.ArgumentCaptor.forClass(Favorite.class);
    verify(favoriteMapper).insert(captor.capture());
    assertEquals(Long.valueOf(7L), captor.getValue().getUserId());
    assertEquals(Long.valueOf(99L), captor.getValue().getScenicSpotId());

    verify(spotQuery).findOnSaleByIdOrThrow(99L);
    verify(favoriteMapper).selectOne(any());
    verifyNoMoreInteractions(favoriteMapper);
  }

  @Test
  void unavailableScenicSpotCannotBeFavorited() {
    FavoriteMapper favoriteMapper = mock(FavoriteMapper.class);
    UserService userService = mock(UserService.class);
    ScenicSpotQueryService spotQuery = mock(ScenicSpotQueryService.class);

    FavoriteService service = new FavoriteServiceImpl(
      favoriteMapper,
      mock(ScenicSpotMapper.class),
      spotQuery,
      userService
    );

    AppUser currentUser = new AppUser();
    currentUser.setId(7L);
    when(userService.getCurrentUserEntity("user-a"))
      .thenReturn(currentUser);

    // 模拟景点存在性或上架检查失败，不访问真实数据库。
    BusinessException unavailable = new BusinessException(
      HttpStatus.NOT_FOUND,
      "景点不存在或已下架"
    );
    when(spotQuery.findOnSaleByIdOrThrow(99L)).thenThrow(unavailable);

    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> service.addScenicSpot("user-a", 99L)
    );

    assertSame(unavailable, exception);
    verify(spotQuery).findOnSaleByIdOrThrow(99L);

    // 上架检查失败后立即退出，不能继续查询或写入收藏。
    verifyNoInteractions(favoriteMapper);
  }

  @Test
  void favoriteListOnlyQueriesCurrentUser() {
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), ""),
      Favorite.class
    );

    FavoriteMapper favoriteMapper = mock(FavoriteMapper.class);
    ScenicSpotMapper spotMapper = mock(ScenicSpotMapper.class);
    UserService userService = mock(UserService.class);

    FavoriteService service = new FavoriteServiceImpl(
      favoriteMapper,
      spotMapper,
      mock(ScenicSpotQueryService.class),
      userService
    );

    AppUser currentUser = new AppUser();
    currentUser.setId(7L);
    when(userService.getCurrentUserEntity("user-a"))
      .thenReturn(currentUser);

    when(favoriteMapper.selectList(any())).thenAnswer(invocation -> {
      LambdaQueryWrapper<Favorite> query = invocation.getArgument(0);

      // 只检查 WHERE 条件，排序不影响用户隔离。
      String condition = query.getExpression().getNormal().getSqlSegment();
      for (var entry : query.getParamNameValuePairs().entrySet()) {
        condition = condition.replace(
          "#{ew.paramNameValuePairs." + entry.getKey() + "}",
          String.valueOf(entry.getValue())
        );
      }
      condition = condition.replace("(", "").replace(")", "")
        .replaceAll("\\s+", " ").trim();

      assertEquals("user_id = 7", condition);
      return List.of();
    });

    assertTrue(service.listScenicSpots("user-a").isEmpty());

    verify(favoriteMapper).selectList(any());
    // 没有收藏时无需访问景点表。
    verifyNoInteractions(spotMapper);
  }
}
