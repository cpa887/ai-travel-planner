package com.example.backend.service;

import com.example.backend.dto.AiConversationMessage;
import com.example.backend.exception.BusinessException;
import com.example.backend.service.impl.AiConversationStreamServiceImpl;
import com.example.backend.vo.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedConstruction;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 真实运行流式编排与 Session，模拟传输、调度和业务，不调用外部服务。 */
class AiConversationStreamServiceTest {
  private final AiConversationService business = mock(AiConversationService.class);
  private final Executor executor = mock(Executor.class);
  private final ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
  private final ScheduledFuture<?> heartbeat = mock(ScheduledFuture.class);
  private final List<Event> events = new ArrayList<>();
  private final List<Runnable> tasks = new ArrayList<>();
  private final Instant version = Instant.parse("2026-10-22T01:02:03.123456789Z");
  private MockedConstruction<SseEmitter> construction;
  private AiConversationStreamService service;
  private String failOnEvent;

  private record Event(String name, AiStreamEventVO data) {}

  @BeforeEach
  void setUp() {
    construction = mockConstruction(SseEmitter.class, (emitter, context) -> {
      assertEquals(180_000L, context.arguments().getFirst());
      doAnswer(call -> {
        SseEmitter.SseEventBuilder builder = call.getArgument(0);
        var parts = builder.build();
        String name = parts.stream().map(part -> part.getData())
          .filter(String.class::isInstance).map(String.class::cast)
          .filter(text -> text.startsWith("event:"))
          .findFirst().orElseThrow().split("\n")[0].substring(6);
        if (name.equals(failOnEvent)) throw new IOException("模拟断开");
        AiStreamEventVO data = parts.stream().map(part -> part.getData())
          .filter(AiStreamEventVO.class::isInstance).map(AiStreamEventVO.class::cast)
          .findFirst().orElseThrow();
        events.add(new Event(name, data));
        return null;
      }).when(emitter).send(any(SseEmitter.SseEventBuilder.class));
    });
    doReturn(heartbeat).when(scheduler).scheduleWithFixedDelay(
      any(Runnable.class), eq(15L), eq(15L), eq(TimeUnit.SECONDS));
    // 手动执行队列任务，精确检查后台任务开始之前的行为，不依赖 sleep。
    doAnswer(call -> { tasks.add(call.getArgument(0)); return null; })
      .when(executor).execute(any());
    service = new AiConversationStreamServiceImpl(business, executor, scheduler);
  }

  @AfterEach
  void close() { construction.close(); }

  private AiConversationVO result(String reply, boolean hasDraft) {
    var draft = hasDraft ? new AiTravelPlanDraftVO(
      "草稿", "北京", null, 1, null, "", List.of()) : null;
    return new AiConversationVO("conversation", List.of(
      new AiConversationMessage("user", "请求"),
      new AiConversationMessage("assistant", reply)), null, draft, version);
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void successSendsOnlyValidatedReplyThenFinalVersion(boolean hasDraft) {
    // emoji 正好位于 UTF-16 截断容易出错的位置。
    String reply = "好".repeat(23) + "😀" + "已验证回复".repeat(12);
    when(business.sendMessage(eq("alice"), eq("conversation"), eq("请求"), any()))
      .thenAnswer(call -> {
        Consumer<String> progress = call.getArgument(3);
        progress.accept("正在理解你的需求");
        // 业务尚未返回时不得发送 delta 或成功事件。
        assertTrue(events.stream().noneMatch(e -> List.of("delta", "complete").contains(e.name())));
        return result(reply, hasDraft);
      });
    var emitter = service.stream("alice", "conversation", "请求");
    assertEquals(List.of("start"), events.stream().map(Event::name).toList());
    verifyNoInteractions(business);
    tasks.getFirst().run();

    var chunks = events.stream().filter(e -> e.name().equals("delta"))
      .map(e -> e.data().message()).toList();
    assertEquals(reply, String.join("", chunks));
    assertTrue(chunks.size() > 1);
    for (String chunk : chunks) {
      assertTrue(chunk.codePointCount(0, chunk.length()) <= 24);
      assertFalse(Character.isLowSurrogate(chunk.charAt(0)));
      assertFalse(Character.isHighSurrogate(chunk.charAt(chunk.length() - 1)));
    }
    assertEquals("complete", events.getLast().name());
    assertEquals(version, events.getLast().data().updatedAt());
    assertEquals(hasDraft, events.getLast().data().hasDraft());
    assertTrue(events.stream().allMatch(e -> e.data().conversationId().equals("conversation")));
    verify(business).sendMessage(eq("alice"), eq("conversation"), eq("请求"), any());
    verifyNoMoreInteractions(business);
    verify(heartbeat).cancel(false);
    verify(emitter).complete();
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 404, 409, 429, 502, 504})
  void businessFailureSendsSafeErrorAndNeverSuccess(int status) {
    when(business.sendMessage(anyString(), anyString(), anyString(), any()))
      .thenThrow(new BusinessException(HttpStatus.valueOf(status), "PRIVATE_INTERNAL_DETAIL"));
    var emitter = service.stream("alice", "conversation", "请求");
    tasks.getFirst().run();
    assertEquals(List.of("start", "progress", "error"), events.stream().map(Event::name).toList());
    assertEquals("AI_" + status, events.getLast().data().code());
    assertFalse(events.toString().contains("PRIVATE_INTERNAL_DETAIL"));
    verify(heartbeat).cancel(false);
    verify(emitter).complete();
  }

  @Test
  void unexpectedFailureDoesNotLeakExceptionText() {
    when(business.sendMessage(anyString(), anyString(), anyString(), any()))
      .thenThrow(new IllegalStateException("PRIVATE_REDIS_DETAIL"));
    service.stream("alice", "conversation", "请求");
    tasks.getFirst().run();
    assertEquals("error", events.getLast().name());
    assertEquals("AI_STREAM_FAILED", events.getLast().data().code());
    assertFalse(events.toString().contains("PRIVATE_REDIS_DETAIL"));
    assertTrue(events.stream().noneMatch(e -> e.name().equals("complete")));
    verify(heartbeat).cancel(false);
  }

  @Test
  void rejectedWorkerDoesNotCallBusinessAndCancelsHeartbeat() {
    doThrow(new RejectedExecutionException()).when(executor).execute(any());
    var emitter = service.stream("alice", "conversation", "请求");
    assertEquals(List.of("start", "error"), events.stream().map(Event::name).toList());
    assertEquals("AI_BUSY", events.getLast().data().code());
    verifyNoInteractions(business);
    verify(heartbeat).cancel(false);
    verify(emitter).complete();
  }

  @Test
  void rejectedHeartbeatDoesNotSubmitBusiness() {
    doThrow(new RejectedExecutionException()).when(scheduler)
      .scheduleWithFixedDelay(any(Runnable.class), anyLong(), anyLong(), any());
    var emitter = service.stream("alice", "conversation", "请求");
    assertEquals("AI_BUSY", events.getLast().data().code());
    verifyNoInteractions(executor, business);
    verify(emitter).complete();
  }

  @Test
  void disconnectedBeforeWorkerStartsSkipsBusiness() {
    service.stream("alice", "conversation", "请求");
    failOnEvent = "progress";
    tasks.getFirst().run();
    verifyNoInteractions(business);
    assertEquals(List.of("start"), events.stream().map(Event::name).toList());
    verify(heartbeat).cancel(false);
  }

  @Test
  void disconnectAfterBusinessReturnsDoesNotRetryMessage() {
    when(business.sendMessage(anyString(), anyString(), anyString(), any()))
      .thenReturn(result("已保存的回复", true));
    service.stream("alice", "conversation", "请求");
    failOnEvent = "delta";
    tasks.getFirst().run();
    verify(business).sendMessage(eq("alice"), eq("conversation"), eq("请求"), any());
    verifyNoMoreInteractions(business);
    assertEquals(List.of("start", "progress"), events.stream().map(Event::name).toList());
    verify(heartbeat).cancel(false);
  }
}
