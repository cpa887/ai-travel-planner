package com.example.backend.service;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * AI 对话流式入口。
 * 复用现有对话业务，通过 SSE 返回进度和已验证的回复。
 */
public interface AiConversationStreamService {

  /**
   * 为当前登录用户处理一条消息。
   * username 来自登录身份，不接受前端自行指定。
   */
  SseEmitter stream(
    String username,
    String conversationId,
    String content
  );
}
