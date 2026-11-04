package com.example.backend.service;

import com.example.backend.vo.AiStreamEventVO;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 管理一次 SSE 请求的连接状态和心跳。
 * 每次请求单独创建，不注册为 Spring 单例 Bean。
 */
public class AiStreamSession {

  private final String conversationId;
  // Spring MVC 管理的 SSE 响应对象，用于向浏览器持续发送事件。
  private final SseEmitter emitter;

  // 当前连接是否已关闭；发送与清理在同步方法中协调。
  private boolean closed;
  // 当前连接的周期心跳任务，连接结束时取消。
  private ScheduledFuture<?> heartbeatTask;

  public AiStreamSession(String conversationId, SseEmitter emitter) {
    this.conversationId = conversationId;
    this.emitter = emitter;

    // 正常结束或连接异常时，停止后续发送并取消心跳。
    emitter.onCompletion(this::stop);
    emitter.onError(error -> stop());

    // 超时只结束连接，不宣称业务成功。
    // 前端没有收到 complete 时，需要重新读取对话确认最终状态。
    emitter.onTimeout(this::complete);
  }

  /** 将响应对象交给 Controller，连接的发送与清理由本会话统一管理。 */
  public SseEmitter emitter() {
    return emitter;
  }

  /**
   * 心跳只维持连接，不包含消息正文、模型结果或敏感信息。
   */
  public synchronized void startHeartbeat(
    ScheduledExecutorService scheduler
  ) {
    if (closed || heartbeatTask != null) {
      return;
    }

    // 首次等待 15 秒；以后从上一次心跳任务结束起再等 15 秒，避免按固定时刻追赶发送。
    heartbeatTask = scheduler.scheduleWithFixedDelay(
      () -> send(
        "heartbeat",
        new AiStreamEventVO(
          conversationId, null, null, null, null
        )
      ),
      15,
      15,
      TimeUnit.SECONDS
    );
  }

  /**
   * 串行发送，避免心跳与业务线程同时操作连接。
   * 返回 false 表示连接已不可用。
   */
  // 心跳线程、业务线程和关闭回调共享同一把实例锁，让检查 closed 与发送保持串行。
  // Java 的锁可重入，因此 send 出错时调用同样加锁的 stop 不会自己锁住自己。
  public synchronized boolean send(
    String eventName,
    AiStreamEventVO data
  ) {
    if (closed) {
      return false;
    }

    try {
      emitter.send(
        SseEmitter.event()
          .name(eventName)
          .data(data, MediaType.APPLICATION_JSON)
      );
      return true;
    } catch (IOException | IllegalStateException exception) {
      // 客户端断开或连接已经结束，停止发送和心跳。
      // 不把传输异常抛回业务层，避免干扰已经开始的校验和保存。
      stop();
      return false;
    }
  }

  /**
   * 结束传输，不代表业务成功。
   * 业务成功需要调用方先发送 complete 事件。
   */
  public synchronized void complete() {
    if (closed) {
      return;
    }

    stop();
    emitter.complete();
  }

  /**
   * 只清理本连接的资源，可以被多个生命周期回调重复调用。
   */
  private synchronized void stop() {
    closed = true;

    if (heartbeatTask != null) {
      // 不打断正在执行的线程，取消之后的周期执行。
      heartbeatTask.cancel(false);
      heartbeatTask = null;
    }
  }
}
