package com.example.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * SSE 后台任务与心跳使用的线程资源。
 * 由 Spring 统一创建和关闭，不为每次请求单独创建线程池。
 */
@Configuration
public class AiStreamConfig {

  @Bean(destroyMethod = "shutdownNow")
  public ThreadPoolExecutor aiStreamExecutor() {
    return new ThreadPoolExecutor(
      // 本地第一版最多同时处理 4 个流式业务请求。
      4,
      4,
      0L,
      TimeUnit.MILLISECONDS,

      // 最多等待 8 个请求，避免无限排队占用资源。
      new ArrayBlockingQueue<>(8),

      // 为线程命名，方便定位服务端日志。
      Thread.ofPlatform()
        .name("ai-stream-worker-", 0)
        .factory(),

      // 满载时明确拒绝；后续流式入口会转成安全的繁忙提示。
      // 不让提交任务的 HTTP 请求线程代替执行耗时业务。
      new ThreadPoolExecutor.AbortPolicy()
    );
  }

  @Bean(destroyMethod = "shutdownNow")
  public ScheduledThreadPoolExecutor aiStreamHeartbeatExecutor() {
    // 心跳独立于模型业务线程池：即使工作线程都在等待模型，心跳仍有线程可执行。
    var executor = new ScheduledThreadPoolExecutor(
      2,
      Thread.ofPlatform()
        .name("ai-stream-heartbeat-", 0)
        .factory()
    );

    // 连接结束后取消心跳，立即从调度队列移除对应任务。
    executor.setRemoveOnCancelPolicy(true);

    // 应用关闭后，不再继续执行已有的延迟或周期任务。
    executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
    executor.setContinueExistingPeriodicTasksAfterShutdownPolicy(false);

    return executor;
  }
}
