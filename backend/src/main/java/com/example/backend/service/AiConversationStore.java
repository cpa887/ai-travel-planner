package com.example.backend.service;

import com.example.backend.dto.AiConversationContext;

/**
 * AI 对话上下文存储。
 */
public interface AiConversationStore {

  /**
   * 保存完整上下文，并刷新有效期。
   * 调用方必须先完成需求和草稿校验。
   */
  void save(AiConversationContext context);

  /**
   * 读取当前用户的对话。
   * 对话不存在、已过期或不属于当前用户时，返回 404。
   */
  AiConversationContext get(Long userId, String conversationId);

  /**
   * 删除当前用户的对话。
   * 对话已经不存在时，也视为删除成功。
   */
  void delete(Long userId, String conversationId);

  /** 用户删除提交后，清理该用户全部临时对话（含草稿）。 */
  void deleteAllForUser(Long userId);

  /**
   * 仅当旧上下文未被删除、过期或修改时，替换为新上下文。
   */
  void replace(AiConversationContext previous, AiConversationContext updated);
}
