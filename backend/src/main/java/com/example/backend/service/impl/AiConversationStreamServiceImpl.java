package com.example.backend.service.impl;

import com.example.backend.exception.BusinessException;
import com.example.backend.service.AiConversationService;
import com.example.backend.service.AiConversationStreamService;
import com.example.backend.service.AiStreamSession;
import com.example.backend.vo.AiStreamEventVO;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;

/**
 * 将已有对话业务结果转换为 SSE 事件。
 * 不复制需求识别、草稿生成、校验或 Redis 更新逻辑。
 */
@Service
public class AiConversationStreamServiceImpl implements AiConversationStreamService {

  private final AiConversationService conversationService;
  private final Executor executor;
  private final ScheduledExecutorService heartbeatExecutor;

  public AiConversationStreamServiceImpl(
    AiConversationService conversationService,
    @Qualifier("aiStreamExecutor") Executor executor,
    @Qualifier("aiStreamHeartbeatExecutor")
    ScheduledExecutorService heartbeatExecutor
  ) {
    this.conversationService = conversationService;
    this.executor = executor;
    this.heartbeatExecutor = heartbeatExecutor;
  }

  /**
   * 创建连接并提交后台任务，及时返回给 MVC。
   * username 必须由 Controller 从登录身份中取得。
   */
  @Override
  public SseEmitter stream(
    String username,
    String conversationId,
    String content
  ) {
    // 一轮可能包含两次 Python 调用，为处理过程预留 180 秒。
    var session = new AiStreamSession(
    // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
      conversationId,
      new SseEmitter(180_000L)
    );

    session.send("start", new AiStreamEventVO(
      conversationId, "请求已开始", null, null, null
    ));

    try {
      // 排队和模型等待期间均可发送心跳。
      session.startHeartbeat(heartbeatExecutor);
      executor.execute(
        () -> process(session, username, conversationId, content)
      );
    } catch (RejectedExecutionException exception) {
      // 线程池满载或应用正在关闭，不调用业务服务。
      sendError(
        // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
        session, conversationId,
        "AI_BUSY", "当前请求较多，请稍后再试"
      );
      session.complete();
    }

    return session.emitter();
  }

  private void process(
    AiStreamSession session,
    String username,
    String conversationId,
    String content
  ) {
    try {
      // 若排队期间连接已结束，不再开始新的模型调用。
      boolean connected = session.send("progress", new AiStreamEventVO(
        conversationId, "正在读取对话", null, null, null
      ));
      if (!connected) {
        return;
      }

      // 复用现有业务：解析、校验、版本比较及 Redis 更新均在其中完成。
      var result = conversationService.sendMessage(
        username,
      // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
        conversationId,
        content,
        // 业务层调用 progress.accept 时会执行此 lambda，把阶段文本转换成 SSE 事件。
        // 回调仍在当前业务线程上执行；它本身不会另起线程，也不把模型原文推给前端。
        stage -> session.send("progress", new AiStreamEventVO(
          conversationId, stage, null, null, null
        ))
      );

      // 方法成功返回意味着上下文已经写入 Redis。
      // 只拆分已验证的助手回复，不发送模型原始 JSON。
      String reply = result.messages().getLast().content();

      for (int offset = 0; offset < reply.length();) {
        // 按 Unicode 码点切分，避免把 emoji 的代理对截成两半。
        int count = Math.min(
          24,
          reply.codePointCount(offset, reply.length())
        );
        int end = reply.offsetByCodePoints(offset, count);

        boolean sent = session.send("delta", new AiStreamEventVO(
        // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
          conversationId,
          reply.substring(offset, end),
          null,
          null,
          null
        ));

        if (!sent) {
          // 连接断开不撤销已保存结果，刷新后可从 Redis 恢复。
          return;
        }
        offset = end;
      }

      session.send("complete", new AiStreamEventVO(
      // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
        conversationId,
        null,
        result.updatedAt(),
        result.draft() != null,
        null
      ));
    } catch (BusinessException exception) {
      // 使用固定提示，不直接输出异常文本。
      int status = exception.getStatusCode().value();
      String message = switch (status) {
        case 400 -> "请求内容不符合要求，请检查后重试";
        case 404 -> "对话不存在或已过期，请新建对话";
        case 409 -> "对话已变化，请重新读取后再操作";
        case 429 -> "AI 请求过于频繁，请稍后再试";
        case 504 -> "AI 处理超时，请先重新读取对话确认状态";
        default -> "AI 暂时无法完成请求，请先重新读取对话确认状态";
      };

      sendError(
        session, conversationId, "AI_" + status, message
      );
    } catch (Exception exception) {
      // 包括存储异常等未知失败，不暴露底层信息。
      // 结果可能不确定，提示重新读取，不能自动重发消息。
      sendError(
        session,
      // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
        conversationId,
        "AI_STREAM_FAILED",
        "处理未能正常完成，请先重新读取对话确认状态"
      );
    } finally {
      // 成功、业务失败或提前返回，都取消心跳并结束传输。
      session.complete();
    }
  }

  private void sendError(
    AiStreamSession session,
    // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
    String conversationId,
    String code,
    // 本轮用户输入，与已保存的历史消息分开传递。
    String message
  ) {
    session.send("error", new AiStreamEventVO(
      conversationId, message, null, null, code
    ));
  }
}
