package com.example.backend.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.backend.entity.AppUser;
import com.example.backend.entity.TravelPlan;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.PlanDayMapper;
import com.example.backend.mapper.PlanItemMapper;
import com.example.backend.mapper.TravelPlanMapper;
import com.example.backend.service.impl.TravelPlanServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TravelPlanServiceTest {

  @Test
  void deletingUnownedPlanMustNotDeleteData() {
    // 初始化字段映射，不连接数据库。
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), ""),
      TravelPlan.class
    );

    TravelPlanMapper planMapper = mock(TravelPlanMapper.class);
    PlanDayMapper dayMapper = mock(PlanDayMapper.class);
    PlanItemMapper itemMapper = mock(PlanItemMapper.class);
    UserService userService = mock(UserService.class);

    TravelPlanService service = new TravelPlanServiceImpl(
      planMapper, dayMapper, itemMapper, null, userService, null
    );

    AppUser currentUser = new AppUser();
    currentUser.setId(7L);
    when(userService.getCurrentUserEntity("user-a"))
      .thenReturn(currentUser);

    when(planMapper.selectOne(any())).thenAnswer(invocation -> {
      LambdaQueryWrapper<TravelPlan> query = invocation.getArgument(0);

      // 仅在测试中展开绑定参数，检查实际提交给 Mapper 的查询条件。
      String condition = query.getSqlSegment();
      for (var entry : query.getParamNameValuePairs().entrySet()) {
        condition = condition.replace(
          "#{ew.paramNameValuePairs." + entry.getKey() + "}",
          String.valueOf(entry.getValue())
        );
      }

      condition = condition.replace("(", "").replace(")", "")
        .replaceAll("\\s+", " ").trim();

      assertEquals(
        "id = 99 AND user_id = 7",
        condition,
        "查询必须同时限制目标计划和当前用户"
      );

      // 模拟该用户没有这份计划。
      return null;
    });

    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> service.delete("user-a", 99L)
    );

    // 计划不存在或不属于当前用户，统一返回 404。
    assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    assertEquals("旅游计划不存在", exception.getReason());
    verify(planMapper).selectOne(any());

    // 归属检查失败后，只允许发生查询，不能执行删除或其他数据库操作。
    verifyNoMoreInteractions(planMapper);

    // 归属查询未命中时，不应继续读取每日安排和行程。
    verifyNoInteractions(dayMapper, itemMapper);
  }

  @Test
  void detailQueryMustRestrictPlanAndCurrentUser() {
    // 初始化字段映射，不连接数据库。
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), ""),
      TravelPlan.class
    );

    TravelPlanMapper planMapper = mock(TravelPlanMapper.class);
    PlanDayMapper dayMapper = mock(PlanDayMapper.class);
    PlanItemMapper itemMapper = mock(PlanItemMapper.class);
    UserService userService = mock(UserService.class);

    TravelPlanService service = new TravelPlanServiceImpl(
      planMapper, dayMapper, itemMapper, null, userService, null
    );

    AppUser currentUser = new AppUser();
    currentUser.setId(7L);
    when(userService.getCurrentUserEntity("user-a"))
      .thenReturn(currentUser);

    when(planMapper.selectOne(any())).thenAnswer(invocation -> {
      LambdaQueryWrapper<TravelPlan> query = invocation.getArgument(0);

      // 仅在测试中展开绑定参数，检查实际提交给 Mapper 的查询条件。
      String condition = query.getSqlSegment();
      for (var entry : query.getParamNameValuePairs().entrySet()) {
        condition = condition.replace(
          "#{ew.paramNameValuePairs." + entry.getKey() + "}",
          String.valueOf(entry.getValue())
        );
      }

      condition = condition.replace("(", "").replace(")", "")
        .replaceAll("\\s+", " ").trim();

      assertEquals(
        "id = 99 AND user_id = 7",
        condition,
        "查询必须同时限制目标计划和当前用户"
      );

      // 模拟该用户没有这份计划。
      return null;
    });

    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> service.getMyPlan("user-a", 99L)
    );

    // 计划不存在或不属于当前用户，统一返回 404。
    assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    assertEquals("旅游计划不存在", exception.getReason());
    verify(planMapper).selectOne(any());

    // 归属查询未命中时，不应继续读取每日安排和行程。
    verifyNoInteractions(dayMapper, itemMapper);
  }

  @Test
  void updatingUnownedPlanMustNotWriteData() {
    // 初始化字段映射，不连接数据库。
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), ""),
      TravelPlan.class
    );

    TravelPlanMapper planMapper = mock(TravelPlanMapper.class);
    PlanDayMapper dayMapper = mock(PlanDayMapper.class);
    PlanItemMapper itemMapper = mock(PlanItemMapper.class);
    UserService userService = mock(UserService.class);

    TravelPlanService service = new TravelPlanServiceImpl(
      planMapper, dayMapper, itemMapper, null, userService, null
    );

    AppUser currentUser = new AppUser();
    currentUser.setId(7L);
    when(userService.getCurrentUserEntity("user-a"))
      .thenReturn(currentUser);

    when(planMapper.selectOne(any())).thenAnswer(invocation -> {
      LambdaQueryWrapper<TravelPlan> query = invocation.getArgument(0);

      // 仅在测试中展开绑定参数，检查实际提交给 Mapper 的查询条件。
      String condition = query.getSqlSegment();
      for (var entry : query.getParamNameValuePairs().entrySet()) {
        condition = condition.replace(
          "#{ew.paramNameValuePairs." + entry.getKey() + "}",
          String.valueOf(entry.getValue())
        );
      }

      condition = condition.replace("(", "").replace(")", "")
        .replaceAll("\\s+", " ").trim();

      assertEquals(
        "id = 99 AND user_id = 7",
        condition,
        "查询必须同时限制目标计划和当前用户"
      );

      // 模拟该用户没有这份计划。
      return null;
    });

    BusinessException exception = assertThrows(
      BusinessException.class,
      // 故意传 null：应先拒绝无归属的计划，而不是进入请求校验。
      () -> service.update("user-a", 99L, null)
    );

    // 计划不存在或不属于当前用户，统一返回 404。
    assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    assertEquals("旅游计划不存在", exception.getReason());
    verify(planMapper).selectOne(any());

    // 归属检查失败后，只允许发生查询，不能执行删除或其他数据库操作。
    verifyNoMoreInteractions(planMapper);

    // 归属查询未命中时，不应继续读取每日安排和行程。
    verifyNoInteractions(dayMapper, itemMapper);
  }
}
