package com.example.backend.service;

import com.example.backend.vo.AiStreamEventVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 模拟连接和调度器，不启动服务器、模型或真实定时任务。 */
class AiStreamSessionTest {
  private final SseEmitter emitter = mock(SseEmitter.class);
  private final ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
  private final ScheduledFuture<?> heartbeat = mock(ScheduledFuture.class);
  private final AiStreamEventVO data = new AiStreamEventVO("conversation", "处理阶段", null, null, null);
  private AiStreamSession session;

  @BeforeEach
  void setUp() {
    doReturn(heartbeat).when(scheduler).scheduleWithFixedDelay(
      any(Runnable.class), eq(15L), eq(15L), eq(TimeUnit.SECONDS));
    session = new AiStreamSession("conversation", emitter);
  }

  @Test
  void sendsNamedEventWithOriginalPayload() throws Exception {
    assertTrue(session.send("progress", data));
    var event = ArgumentCaptor.forClass(SseEmitter.SseEventBuilder.class);
    verify(emitter).send(event.capture());
    var parts = event.getValue().build();
    assertTrue(parts.stream().anyMatch(part -> part.getData() instanceof String text
      && text.contains("event:progress")));
    assertTrue(parts.stream().anyMatch(part -> part.getData() == data));
  }

  @Test
  void heartbeatStartsOnceAndStopsAfterCompletion() throws Exception {
    session.startHeartbeat(scheduler);
    session.startHeartbeat(scheduler);
    var task = ArgumentCaptor.forClass(Runnable.class);
    verify(scheduler).scheduleWithFixedDelay(task.capture(), eq(15L), eq(15L), eq(TimeUnit.SECONDS));
    task.getValue().run();
    verify(emitter).send(any(SseEmitter.SseEventBuilder.class));

    session.complete();
    session.complete();
    // 即使已经取出的定时任务又执行一次，也不能写入已关闭连接。
    task.getValue().run();
    assertFalse(session.send("delta", data));
    session.startHeartbeat(scheduler);
    verify(heartbeat).cancel(false);
    verify(emitter).complete();
    verify(emitter, times(1)).send(any(SseEmitter.SseEventBuilder.class));
    verifyNoMoreInteractions(scheduler);
  }

  @Test
  void ioFailureCancelsHeartbeatWithoutEscapingIntoBusiness() throws Exception {
    session.startHeartbeat(scheduler);
    doThrow(new IOException("模拟客户端断开"))
      .when(emitter).send(any(SseEmitter.SseEventBuilder.class));
    assertFalse(assertDoesNotThrow(() -> session.send("progress", data)));
    assertFalse(session.send("delta", data));
    session.complete();
    verify(heartbeat).cancel(false);
    // IO 错误交给容器清理，不再手动完成连接。
    verify(emitter, never()).complete();
    verify(emitter, never()).completeWithError(any());
  }

  @Test
  void alreadyCompletedEmitterStopsFurtherSends() throws Exception {
    session.startHeartbeat(scheduler);
    doThrow(new IllegalStateException("已关闭"))
      .when(emitter).send(any(SseEmitter.SseEventBuilder.class));
    assertFalse(session.send("progress", data));
    assertFalse(session.send("delta", data));
    verify(heartbeat).cancel(false);
    verify(emitter, times(1)).send(any(SseEmitter.SseEventBuilder.class));
  }

  @Test
  void containerCompletionCancelsHeartbeat() {
    session.startHeartbeat(scheduler);
    var callback = ArgumentCaptor.forClass(Runnable.class);
    verify(emitter).onCompletion(callback.capture());
    callback.getValue().run();
    callback.getValue().run();
    assertFalse(session.send("delta", data));
    verify(heartbeat).cancel(false);
    verify(emitter, never()).complete();
  }

  @Test
  @SuppressWarnings("unchecked")
  void containerErrorCancelsHeartbeat() {
    session.startHeartbeat(scheduler);
    ArgumentCaptor<Consumer<Throwable>> callback = ArgumentCaptor.forClass(Consumer.class);
    verify(emitter).onError(callback.capture());
    callback.getValue().accept(new IOException("模拟断开"));
    assertFalse(session.send("delta", data));
    verify(heartbeat).cancel(false);
    verify(emitter, never()).completeWithError(any());
  }

  @Test
  void timeoutClosesTransportWithoutSendingBusinessSuccess() throws Exception {
    session.startHeartbeat(scheduler);
    var callback = ArgumentCaptor.forClass(Runnable.class);
    verify(emitter).onTimeout(callback.capture());
    callback.getValue().run();
    verify(heartbeat).cancel(false);
    verify(emitter).complete();
    // 超时不是业务成功，不能凭空发送 complete 事件。
    verify(emitter, never()).send(any(SseEmitter.SseEventBuilder.class));
    assertFalse(session.send("complete", data));
  }
}
