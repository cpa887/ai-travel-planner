package com.example.backend.service;

import com.example.backend.dto.*;
import com.example.backend.entity.*;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.*;
import com.example.backend.service.impl.TravelPlanServiceImpl;
import com.example.backend.vo.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 所有外部依赖均模拟，不连接数据库、Redis 或模型。 */
class AiDraftSaveTest {
  private final TravelPlanMapper plans = mock(TravelPlanMapper.class);
  private final PlanDayMapper days = mock(PlanDayMapper.class);
  private final PlanItemMapper items = mock(PlanItemMapper.class);
  private final ScenicSpotMapper spots = mock(ScenicSpotMapper.class);
  private final UserService users = mock(UserService.class);
  private final AiConversationStore store = mock(AiConversationStore.class);
  private final UUID conversationId = UUID.randomUUID();
  private final Instant version = Instant.parse("2026-10-20T01:02:03.123456789Z");
  private TravelPlanServiceImpl service;

  @BeforeEach
  void setUp() {
    service = spy(new TravelPlanServiceImpl(plans, days, items, spots, users, store));
    AppUser user = new AppUser();
    user.setId(7L);
    when(users.getCurrentUserEntity("alice")).thenReturn(user);
  }

  private AiTravelPlanDraftVO draft(Long spotId) {
    return new AiTravelPlanDraftVO(
      "服务端草稿", "北京", null, 1, new BigDecimal("5000"), "历史文化",
      List.of(new PlanDayVO(null, 1, null, "第一天",
        List.of(new PlanItemVO(null, "MORNING", spotId,
          "上午活动", "保留备注", 1, null, null))))
    );
  }

  private void storedDraft(AiTravelPlanDraftVO draft) {
    when(store.get(7L, conversationId.toString())).thenReturn(
      new AiConversationContext(conversationId.toString(), 7L,
        List.of(), null, draft, version)
    );
  }

  private TravelPlanRequest request(Instant timestamp) {
    // 故意提交伪造字段，验证它们不会覆盖服务端草稿。
    return new TravelPlanRequest("伪造标题", "伪造城市", null, 99,
      BigDecimal.ONE, "伪造描述", List.of(), conversationId, timestamp);
  }

  private void allowInsert() {
    when(plans.insert(any(TravelPlan.class))).thenAnswer(invocation -> {
      invocation.<TravelPlan>getArgument(0).setId(100L);
      return 1;
    });
    // 本组测试检查写入数据，详情读取由已有测试覆盖。
    doReturn(null).when(service).getMyPlan("alice", 100L);
  }

  @Test
  void savesServerDraftWithCurrentUser() {
    storedDraft(draft(11L));
    ScenicSpot spot = new ScenicSpot();
    spot.setStatus("ON_SALE");
    when(spots.selectById(11L)).thenReturn(spot);
    allowInsert();

    service.create("alice", request(version));

    verify(plans).insert(argThat((TravelPlan plan) ->
      "服务端草稿".equals(plan.getPlanName()) &&
      "北京".equals(plan.getDestination()) &&
      plan.getTravelDays() == 1 &&
      new BigDecimal("5000").equals(plan.getBudget()) &&
      Long.valueOf(7L).equals(plan.getUserId())));
    verify(days).insert(argThat((PlanDay day) ->
      day.getDayNumber() == 1 && Long.valueOf(100L).equals(day.getPlanId())));
    verify(items).insert(argThat((PlanItem item) ->
      Long.valueOf(11L).equals(item.getScenicSpotId()) &&
      "上午活动".equals(item.getTitle())));
    verify(store).get(7L, conversationId.toString());
    verifyNoMoreInteractions(store);
  }

  @Test
  void customActivityDoesNotRequireScenicSpot() {
    storedDraft(draft(null));
    allowInsert();
    service.create("alice", request(version));
    verifyNoInteractions(spots);
    verify(plans).insert(any(TravelPlan.class));
  }

  @Test
  void staleVersionDoesNotWrite() {
    storedDraft(draft(null));
    assertRejected(request(version.minusNanos(1)), HttpStatus.CONFLICT);
  }

  @Test
  void missingVersionDoesNotReadContextOrWrite() {
    assertRejected(request(null), HttpStatus.BAD_REQUEST);
    verifyNoInteractions(store);
  }

  @Test
  void missingOrOtherUsersConversationDoesNotWrite() {
    when(store.get(7L, conversationId.toString())).thenThrow(
      new BusinessException(HttpStatus.NOT_FOUND, "对话不存在或已过期"));
    assertRejected(request(version), HttpStatus.NOT_FOUND);
    verify(store).get(7L, conversationId.toString());
  }

  @Test
  void conversationWithoutDraftDoesNotWrite() {
    storedDraft(null);
    assertRejected(request(version), HttpStatus.BAD_REQUEST);
  }

  @Test
  void offSaleScenicSpotDoesNotWrite() {
    storedDraft(draft(11L));
    ScenicSpot spot = new ScenicSpot();
    spot.setStatus("OFF_SALE");
    when(spots.selectById(11L)).thenReturn(spot);
    assertRejected(request(version), HttpStatus.BAD_REQUEST);
  }

  @Test
  void deletedScenicSpotDoesNotWrite() {
    storedDraft(draft(11L));
    assertRejected(request(version), HttpStatus.BAD_REQUEST);
  }

  @Test
  void manualCreationUsesSubmittedFieldsAndCurrentUser() {
    allowInsert();
    service.create("alice", new TravelPlanRequest(
      "手动计划", "北京", null, 1, BigDecimal.TEN, null, List.of()));
    // 手动创建保存用户填写的内容，所属用户由登录身份决定。
    verify(plans).insert(argThat((TravelPlan plan) ->
      "手动计划".equals(plan.getPlanName()) &&
      "北京".equals(plan.getDestination()) &&
      Long.valueOf(7L).equals(plan.getUserId())));
    verifyNoInteractions(store);
  }

  @Test
  void versionWithoutConversationIdIsRejected() {
    assertRejected(new TravelPlanRequest(
      "手动计划", "北京", null, 1, BigDecimal.TEN, null,
      List.of(), null, version), HttpStatus.BAD_REQUEST);
    verifyNoInteractions(store);
  }

  private void assertRejected(TravelPlanRequest request, HttpStatus status) {
    BusinessException error = assertThrows(BusinessException.class,
      () -> service.create("alice", request));
    assertEquals(status, error.getStatusCode());
    verifyNoInteractions(plans, days, items);
  }
}
