package com.example.backend.service;

import com.example.backend.client.AiPlanClient;
import com.example.backend.dto.*;
import com.example.backend.entity.AppUser;
import com.example.backend.exception.BusinessException;
import com.example.backend.service.impl.AiConversationServiceImpl;
import com.example.backend.vo.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 对话编排测试：存储、模型和草稿服务全部模拟，不访问外部服务。 */
class AiConversationServiceTest {
  private final UserService users = mock(UserService.class);
  private final AiConversationStore store = mock(AiConversationStore.class);
  private final AiPlanClient client = mock(AiPlanClient.class);
  private final AiTravelPlanService plans = mock(AiTravelPlanService.class);
  private final AiConversationServiceImpl service =
    new AiConversationServiceImpl(users, store, client, plans);
  private final AiTravelRequirements requirements = new AiTravelRequirements(
    "北京", 1, new BigDecimal("500"), 2, List.of("轻松"));

  @BeforeEach
  void setUp() {
    AppUser user = new AppUser();
    user.setId(7L);
    when(users.getCurrentUserEntity("alice")).thenReturn(user);
  }

  private AiTravelPlanDraftVO draft(String name) {
    return new AiTravelPlanDraftVO(name, "北京", null, 1,
      new BigDecimal("500"), "", List.of(new PlanDayVO(null, 1, null, "",
        List.of(new PlanItemVO(null, "MORNING", null, "休息", "", 1, null, null)))));
  }

  private AiConversationContext context(AiTravelPlanDraftVO draft) {
    var context = new AiConversationContext("conversation", 7L, List.of(),
      requirements, draft, Instant.parse("2026-10-19T00:00:00Z"));
    when(store.get(7L, "conversation")).thenReturn(context);
    return context;
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void regenerationUsesExistingRequirementsWithOrWithoutDraft(boolean hasDraft) {
    var previous = context(hasDraft ? draft("旧行程") : null);
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "REGENERATE", "准备重新生成", requirements, List.of()));
    var generated = draft("重新规划");
    when(plans.generateForConversation(eq(requirements), eq("重新生成"), isNull()))
      .thenReturn(generated);
    var response = service.sendMessage("alice", "conversation", "重新生成", stage -> {});
    assertSame(generated, response.draft());
    assertTrue(response.messages().getLast().content().startsWith("已重新生成"));
    verify(client).analyze(argThat(input -> input.requirements().equals(requirements)));
    var order = inOrder(plans, store);
    order.verify(plans).generateForConversation(requirements, "重新生成", null);
    order.verify(store).replace(same(previous), argThat(next -> next.draft() == generated));
    verify(store, never()).delete(anyLong(), anyString());
    verify(store, never()).save(any());
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void failedRegenerationKeepsOriginalDraftState(boolean hasDraft) {
    var previous = context(hasDraft ? draft("旧行程") : null);
    var originalDraft = previous.draft();
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "REGENERATE", "准备重新生成", requirements, List.of()));
    when(plans.generateForConversation(any(), anyString(), isNull()))
      .thenThrow(new BusinessException(HttpStatus.BAD_GATEWAY, "生成失败"));
    assertThrows(BusinessException.class,
      () -> service.sendMessage("alice", "conversation", "重新生成", stage -> {}));
    assertSame(originalDraft, previous.draft());
    verify(store).get(7L, "conversation");
    verifyNoMoreInteractions(store);
  }

  @Test
  void regenerationStillRejectsIncompleteRequirements() {
    context(draft("旧行程"));
    var incomplete = new AiTravelRequirements("北京", 1, null, 2, List.of());
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "REGENERATE", "准备生成", incomplete, List.of("budget")));
    var error = assertThrows(BusinessException.class,
      () -> service.sendMessage("alice", "conversation", "重新生成", stage -> {}));
    assertEquals(HttpStatus.BAD_GATEWAY, error.getStatusCode());
    verifyNoInteractions(plans);
    verify(store, never()).replace(any(), any());
  }

  @Test
  void regenerationConflictCannotOverwriteNewerContext() {
    context(draft("旧行程"));
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "REGENERATE", "准备生成", requirements, List.of()));
    when(plans.generateForConversation(any(), anyString(), isNull())).thenReturn(draft("新行程"));
    doThrow(new BusinessException(HttpStatus.CONFLICT, "版本变化"))
      .when(store).replace(any(), any());
    var error = assertThrows(BusinessException.class,
      () -> service.sendMessage("alice", "conversation", "重新生成", stage -> {}));
    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    verify(store, never()).save(any());
  }

  @ParameterizedTest
  @ValueSource(strings = {"你好", "先介绍一下北京", "为什么第二天安排长城？"})
  void replyPreservesDraftAndDoesNotRequireCompleteRequirements(String message) {
    var unknown = new AiTravelRequirements(null, null, null, null, null);
    var previous = new AiConversationContext("conversation", 7L, List.of(),
      unknown, draft("原行程"), Instant.now());
    when(store.get(7L, "conversation")).thenReturn(previous);
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "REPLY", "咨询答复", unknown,
      List.of("destination", "travelDays", "budget", "travelerCount", "preferences")));
    var response = service.sendMessage("alice", "conversation", message, stage -> {});
    assertSame(previous.draft(), response.draft());
    assertSame(unknown, response.requirements());
    assertEquals("咨询答复", response.messages().getLast().content());
    verifyNoInteractions(plans);
  }

  @Test
  void deletingDraftPreservesMessagesRequirementsAndConversation() {
    var history = List.of(new AiConversationMessage("user", "保留消息"));
    var previous = new AiConversationContext("conversation", 7L, history,
      requirements, draft("旧行程"), Instant.parse("2026-10-19T00:00:00Z"));
    when(store.get(7L, "conversation")).thenReturn(previous);
    var response = service.deleteDraft("alice", "conversation", previous.updatedAt());
    var saved = org.mockito.ArgumentCaptor.forClass(AiConversationContext.class);
    verify(store).get(7L, "conversation");
    verify(store).replace(same(previous), saved.capture());
    var next = saved.getValue();
    assertNull(next.draft());
    assertNull(response.draft());
    assertEquals(previous.conversationId(), next.conversationId());
    assertEquals(previous.userId(), next.userId());
    assertEquals(history, next.messages());
    assertEquals(requirements, next.requirements());
    assertEquals(requirements, response.requirements());
    assertTrue(next.updatedAt().isAfter(previous.updatedAt()));
    assertEquals(next.updatedAt(), response.updatedAt());
    assertNotNull(previous.draft());
    // 不删除整个 Redis Key，也不调用生成或正式保存链路。
    verifyNoMoreInteractions(store);
    verifyNoInteractions(plans, client);
  }

  @Test
  void deletingDraftWithoutVersionDoesNotAccessContext() {
    var error = assertThrows(BusinessException.class,
      () -> service.deleteDraft("alice", "conversation", null));
    assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    verifyNoInteractions(store, plans, client);
  }

  @Test
  void staleDraftDeletionCannotRemoveNewDraft() {
    var previous = context(draft("新草稿"));
    var error = assertThrows(BusinessException.class, () -> service.deleteDraft(
      "alice", "conversation", previous.updatedAt().minusNanos(1)));
    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    verify(store).get(7L, "conversation");
    verifyNoMoreInteractions(store);
    verifyNoInteractions(plans, client);
  }

  @Test
  void deletingAbsentDraftReturnsClear400() {
    var previous = context(null);
    var error = assertThrows(BusinessException.class,
      () -> service.deleteDraft("alice", "conversation", previous.updatedAt()));
    assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    assertEquals("当前对话没有可删除的草稿", error.getReason());
    verify(store).get(7L, "conversation");
    verifyNoMoreInteractions(store);
  }

  @Test
  void draftDeletionOnlyReadsCurrentUsersKey() {
    when(store.get(7L, "others-conversation")).thenThrow(
      new BusinessException(HttpStatus.NOT_FOUND, "对话不存在"));
    var error = assertThrows(BusinessException.class,
      () -> service.deleteDraft("alice", "others-conversation", Instant.now()));
    assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    verify(store).get(7L, "others-conversation");
    verifyNoMoreInteractions(store);
    verifyNoInteractions(plans, client);
  }

  @Test
  void concurrentDraftDeletionConflictDoesNotOverwriteOrDeleteKey() {
    var previous = context(draft("旧草稿"));
    doThrow(new BusinessException(HttpStatus.CONFLICT, "并发更新"))
      .when(store).replace(any(), any());
    var error = assertThrows(BusinessException.class,
      () -> service.deleteDraft("alice", "conversation", previous.updatedAt()));
    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    verify(store).get(7L, "conversation");
    verify(store).replace(same(previous), any());
    verifyNoMoreInteractions(store);
    assertNotNull(previous.draft());
    verifyNoInteractions(plans, client);
  }

  private AiDraftUpdateRequest editRequest(Instant version) {
    return new AiDraftUpdateRequest(version, "手动修改", "杭州", null,
      1, new BigDecimal("800"), "", List.of());
  }

  @Test
  void manualEditPreservesHistoryAndUpdatesRequirementsForNextMessage() {
    var history = List.of(new AiConversationMessage("user", "原消息"));
    var previous = new AiConversationContext("conversation", 7L, history,
      requirements, draft("旧行程"), Instant.parse("2026-10-19T00:00:00Z"));
    when(store.get(7L, "conversation")).thenReturn(previous);
    var request = editRequest(previous.updatedAt());
    var edited = new AiTravelPlanDraftVO("手动修改", "杭州", null, 1,
      new BigDecimal("800"), "", draft("模板").days());
    when(plans.prepareEditedDraft(request)).thenReturn(edited);
    var saved = org.mockito.ArgumentCaptor.forClass(AiConversationContext.class);

    var response = service.updateDraft("alice", "conversation", request);
    verify(store).replace(same(previous), saved.capture());
    var next = saved.getValue();
    assertEquals(previous.userId(), next.userId());
    assertEquals(previous.conversationId(), next.conversationId());
    assertEquals(history, next.messages());
    assertSame(edited, next.draft());
    assertEquals("杭州", next.requirements().destination());
    assertEquals(new BigDecimal("800"), next.requirements().budget());
    assertEquals(edited.travelDays(), next.requirements().travelDays());
    assertEquals(requirements.travelerCount(), next.requirements().travelerCount());
    assertEquals(requirements.preferences(), next.requirements().preferences());
    assertTrue(next.updatedAt().isAfter(previous.updatedAt()));
    assertEquals(next.updatedAt(), response.updatedAt());
    assertEquals("旧行程", previous.draft().planName());
    verifyNoInteractions(client);
    verify(plans, never()).generateForConversation(any(), anyString(), any());
    verify(store, never()).save(any());

    // 模拟下一轮读取已更新的 Redis 内容，确认传给 AI 的是最新草稿和需求。
    when(store.get(7L, "conversation")).thenReturn(next);
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "REPLY", "已了解", next.requirements(), List.of()));
    service.sendMessage("alice", "conversation", "现在的行程是什么？", stage -> {});
    verify(client).analyze(argThat(input -> input.requirements().equals(next.requirements())
      && input.draft().planName().equals("手动修改")));
  }

  @Test
  void staleManualEditDoesNotValidateOrReplace() {
    var previous = context(draft("旧行程"));
    var error = assertThrows(BusinessException.class, () -> service.updateDraft(
      "alice", "conversation", editRequest(previous.updatedAt().minusNanos(1))));
    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    verifyNoInteractions(plans, client);
    verify(store, never()).replace(any(), any());
  }

  @Test
  void missingVersionDoesNotReadOrWriteContext() {
    for (AiDraftUpdateRequest request : java.util.Arrays.asList(null, editRequest(null))) {
      var error = assertThrows(BusinessException.class,
        () -> service.updateDraft("alice", "conversation", request));
      assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }
    verifyNoInteractions(store, plans, client);
  }

  @Test
  void missingDraftRejectsManualEdit() {
    var previous = context(null);
    var error = assertThrows(BusinessException.class, () -> service.updateDraft(
      "alice", "conversation", editRequest(previous.updatedAt())));
    assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    verifyNoInteractions(plans, client);
    verify(store, never()).replace(any(), any());
  }

  @Test
  void manualEditReadsOnlyCurrentUsersContext() {
    when(store.get(7L, "others-conversation")).thenThrow(
      new BusinessException(HttpStatus.NOT_FOUND, "对话不存在"));
    var error = assertThrows(BusinessException.class, () -> service.updateDraft(
      "alice", "others-conversation", editRequest(Instant.now())));
    assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    verify(store).get(7L, "others-conversation");
    verifyNoMoreInteractions(store);
    verifyNoInteractions(plans, client);
  }

  @Test
  void failedManualValidationPreservesOldContext() {
    var previous = context(draft("旧行程"));
    when(plans.prepareEditedDraft(any())).thenThrow(
      new BusinessException(HttpStatus.BAD_REQUEST, "景点已下架"));
    var error = assertThrows(BusinessException.class, () -> service.updateDraft(
      "alice", "conversation", editRequest(previous.updatedAt())));
    assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    verify(store, never()).replace(any(), any());
    verify(store, never()).save(any());
    assertEquals("旧行程", previous.draft().planName());
    verifyNoInteractions(client);
  }

  @Test
  void manualEditAtomicConflictDoesNotFallBackToOverwrite() {
    var previous = context(draft("旧行程"));
    when(plans.prepareEditedDraft(any())).thenReturn(draft("修改后"));
    doThrow(new BusinessException(HttpStatus.CONFLICT, "并发更新"))
      .when(store).replace(any(), any());
    var error = assertThrows(BusinessException.class, () -> service.updateDraft(
      "alice", "conversation", editRequest(previous.updatedAt())));
    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    verify(store, never()).save(any());
    assertEquals("旧行程", previous.draft().planName());
    verifyNoInteractions(client);
  }

  @Test
  void createsDraftOnlyThenReplacesContext() {
    var previous = context(null);
    var generated = draft("新行程");
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "GENERATE", "将要生成", requirements, List.of()));
    when(plans.generateForConversation(eq(requirements), eq("生成行程"), isNull()))
      .thenReturn(generated);
    var response = service.sendMessage("alice", "conversation", "生成行程", stage -> {});
    assertSame(generated, response.draft());
    assertEquals(2, response.messages().size());
    assertTrue(response.messages().getLast().content().startsWith("行程草稿已生成"));
    var order = inOrder(plans, store);
    order.verify(plans).generateForConversation(requirements, "生成行程", null);
    order.verify(store).replace(eq(previous), argThat(next -> next.draft() == generated));
    verify(store, never()).save(any());
    assertNull(previous.draft());
    assertTrue(previous.messages().isEmpty());
  }

  @Test
  void modificationPassesOldDraftAndKeepsOnlyTwentyMessages() {
    var oldDraft = draft("旧行程");
    var history = IntStream.range(0, 20).mapToObj(i ->
      new AiConversationMessage(i % 2 == 0 ? "user" : "assistant", "消息" + i)).toList();
    var previous = new AiConversationContext("conversation", 7L, history,
      requirements, oldDraft, Instant.now());
    when(store.get(7L, "conversation")).thenReturn(previous);
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "MODIFY", "将要修改", requirements, List.of()));
    var updated = draft("轻松行程");
    when(plans.generateForConversation(eq(requirements), eq("轻松一点"), any()))
      .thenReturn(updated);
    var response = service.sendMessage("alice", "conversation", "轻松一点", stage -> {});
    verify(plans).generateForConversation(eq(requirements), eq("轻松一点"),
      argThat(old -> old.planName().equals("旧行程") && old.days().size() == 1));
    assertEquals(updated, response.draft());
    assertEquals(20, response.messages().size());
    assertEquals("消息2", response.messages().getFirst().content());
    assertEquals("轻松一点", response.messages().get(18).content());
    assertEquals(20, previous.messages().size());
    assertSame(oldDraft, previous.draft());
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3})
  void modificationPreservesManualDatesWhenDayCountChanges(int dayCount) {
    var start = LocalDate.of(2026, 11, 1);
    var items = draft("模板").days().getFirst().items();
    // 第二天故意使用不连续日期，确认不会根据开始日期重新推算。
    var oldDraft = new AiTravelPlanDraftVO("手动标题", "北京", start, 2,
      requirements.budget(), "手动说明", List.of(
        new PlanDayVO(null, 1, start, "第一天", items),
        new PlanDayVO(null, 2, start.plusDays(3), "第二天", items)));
    var previous = context(oldDraft);
    var nextRequirements = new AiTravelRequirements("北京", dayCount,
      requirements.budget(), 2, List.of("轻松"));
    var generated = new AiTravelPlanDraftVO("调整后标题", "北京", null, dayCount,
      requirements.budget(), "调整后说明", IntStream.rangeClosed(1, dayCount)
        .mapToObj(n -> new PlanDayVO(null, n, null, "新安排" + n, items)).toList());
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "MODIFY", "调整安排", nextRequirements, List.of()));
    when(plans.generateForConversation(eq(nextRequirements), eq("调整安排"), any()))
      .thenReturn(generated);

    var response = service.sendMessage("alice", "conversation", "调整安排", stage -> {});
    var actual = response.draft();
    assertEquals(start, actual.startDate());
    assertEquals(dayCount, actual.days().size());
    assertEquals(start, actual.days().getFirst().planDate());
    if (dayCount >= 2) assertEquals(start.plusDays(3), actual.days().get(1).planDate());
    if (dayCount == 3) assertNull(actual.days().get(2).planDate());
    assertEquals(generated.planName(), actual.planName());
    assertEquals(generated.description(), actual.description());
    for (int i = 0; i < dayCount; i++) {
      assertEquals(generated.days().get(i).description(), actual.days().get(i).description());
      assertEquals(generated.days().get(i).items(), actual.days().get(i).items());
    }
    verify(plans).generateForConversation(eq(nextRequirements), eq("调整安排"),
      argThat(input -> input.planName().equals("手动标题")
        && input.description().equals("手动说明") && input.days().size() == 2));
    verify(store).replace(same(previous), argThat(next -> next.draft().equals(actual)));
    assertSame(oldDraft, previous.draft());
    assertNull(generated.startDate());
    assertTrue(generated.days().stream().allMatch(day -> day.planDate() == null));
  }

  @Test
  void regenerationDoesNotReuseManualDates() {
    var start = LocalDate.of(2026, 11, 1);
    context(new AiTravelPlanDraftVO("旧行程", "北京", start, 1,
      requirements.budget(), "", List.of(new PlanDayVO(null, 1, start, "",
        draft("模板").days().getFirst().items()))));
    var generated = draft("重新生成");
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "REGENERATE", "重新生成", requirements, List.of()));
    when(plans.generateForConversation(eq(requirements), eq("重新生成"), isNull()))
      .thenReturn(generated);
    var response = service.sendMessage("alice", "conversation", "重新生成", stage -> {});
    assertSame(generated, response.draft());
    assertNull(response.draft().startDate());
    assertNull(response.draft().days().getFirst().planDate());
  }

  @Test
  void failedGenerationDoesNotSaveOrReplaceOldContext() {
    var old = context(draft("旧行程"));
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "MODIFY", "将要修改", requirements, List.of()));
    when(plans.generateForConversation(any(), anyString(), any()))
      .thenThrow(new BusinessException(HttpStatus.BAD_GATEWAY, "模拟校验失败"));
    assertThrows(BusinessException.class,
      () -> service.sendMessage("alice", "conversation", "修改", stage -> {}));
    verify(store, never()).replace(any(), any());
    verify(store, never()).save(any());
    assertEquals("旧行程", old.draft().planName());
    assertTrue(old.messages().isEmpty());
  }

  @Test
  void clarificationDoesNotGenerateAndPreservesDraft() {
    var previous = context(draft("旧行程"));
    var incomplete = new AiTravelRequirements("北京", 1, null, 2, List.of());
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "CLARIFY", "总预算多少？", incomplete, List.of("budget")));
    var response = service.sendMessage("alice", "conversation", "调整预算", stage -> {});
    assertSame(previous.draft(), response.draft());
    assertNull(response.requirements().budget());
    verifyNoInteractions(plans);
    verify(store).replace(eq(previous), any());
  }

  @Test
  void deletedOrChangedConversationDoesNotFallBackToSave() {
    context(null);
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "GENERATE", "将要生成", requirements, List.of()));
    when(plans.generateForConversation(any(), anyString(), isNull()))
      .thenReturn(draft("新行程"));
    doThrow(new BusinessException(HttpStatus.CONFLICT, "对话已变化"))
      .when(store).replace(any(), any());
    var error = assertThrows(BusinessException.class,
      () -> service.sendMessage("alice", "conversation", "生成", stage -> {}));
    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    verify(store, never()).save(any());
  }

  @Test
  void progressIsReportedBeforeSlowWorkAndContextIsSavedLast() {
    var previous = context(null);
    var stages = new java.util.ArrayList<String>();
    var generated = draft("新行程");
    when(client.analyze(any())).thenAnswer(invocation -> {
      // 模型开始执行时，前端所需的阶段通知应已经发出。
      assertEquals(List.of("正在理解你的需求"), stages);
      verify(store, never()).replace(any(), any());
      return new AiConversationAnalyzeVO("GENERATE", "准备生成", requirements, List.of());
    });
    when(plans.generateForConversation(any(), anyString(), isNull())).thenAnswer(invocation -> {
      assertEquals(List.of("正在理解你的需求", "正在查询景点并生成、校验行程草稿"), stages);
      // 开始生成时不能提前覆盖上下文。
      verify(store, never()).replace(any(), any());
      return generated;
    });

    var response = service.sendMessage("alice", "conversation", "生成", stages::add);

    assertSame(generated, response.draft());
    verify(store).replace(same(previous), argThat(next -> next.draft() == generated));
    assertEquals(2, stages.size());
  }

  @Test
  void consultationProgressDoesNotExposeReplyOrStartGeneration() {
    var previous = context(draft("旧行程"));
    var stages = new java.util.ArrayList<String>();
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "REPLY", "旅游咨询回复", requirements, List.of()));

    var response = service.sendMessage("alice", "conversation", "介绍北京", stages::add);

    // 进度只包含固定阶段提示，回复通过最终业务结果单独返回。
    assertEquals(List.of("正在理解你的需求"), stages);
    assertEquals("旅游咨询回复", response.messages().getLast().content());
    assertSame(previous.draft(), response.draft());
    verifyNoInteractions(plans);
  }

  @Test
  void failureAfterProgressStillPreservesOldContext() {
    var previous = context(draft("旧行程"));
    var stages = new java.util.ArrayList<String>();
    when(client.analyze(any())).thenReturn(new AiConversationAnalyzeVO(
      "MODIFY", "准备修改", requirements, List.of()));
    when(plans.generateForConversation(any(), anyString(), any()))
      .thenThrow(new BusinessException(HttpStatus.BAD_GATEWAY, "模拟校验失败"));

    assertThrows(BusinessException.class,
      () -> service.sendMessage("alice", "conversation", "修改", stages::add));

    // 已发出进度不代表业务成功；失败后依然不能保存消息或替换旧草稿。
    assertEquals(List.of("正在理解你的需求", "正在查询景点并生成、校验行程草稿"), stages);
    assertEquals("旧行程", previous.draft().planName());
    assertTrue(previous.messages().isEmpty());
    verify(store).get(7L, "conversation");
    verifyNoMoreInteractions(store);
  }
}
