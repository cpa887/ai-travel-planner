package com.example.backend.service;

import com.example.backend.dto.AiDraftUpdateRequest;
import com.example.backend.vo.AiConversationVO;
import java.time.Instant;
import java.util.function.Consumer;

/**
 * AI 对话业务。
 */
public interface AiConversationService {

  /**
   * 为当前登录用户创建一个空对话。
   */
  AiConversationVO create(String username);

  /**
   * 读取当前登录用户的对话。
   */
  AiConversationVO get(String username, String conversationId);

  /**
   * 删除当前登录用户的对话。
   */
  void delete(String username, String conversationId);

  /**
   * 处理消息，并在执行期间通知当前阶段。
   * 回调只接收安全的固定提示，不传递模型原文或内部异常。
   */
  AiConversationVO sendMessage(
    String username,
    // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
    String conversationId,
    // 本轮用户输入，与已保存的历史消息分开传递。
    String message,
    Consumer<String> progress
  );

  /**
   * 保存当前对话的草稿修改，返回更新后的对话和版本。
   */
  AiConversationVO updateDraft(String username, String conversationId, AiDraftUpdateRequest request);

  /**
   * 只删除当前草稿，保留聊天消息和已识别需求。
   */
  AiConversationVO deleteDraft(String username, String conversationId, Instant expectedUpdatedAt);
}
