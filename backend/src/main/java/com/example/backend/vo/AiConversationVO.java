package com.example.backend.vo;

import com.example.backend.dto.AiConversationContext;
import com.example.backend.dto.AiConversationMessage;
import com.example.backend.dto.AiTravelRequirements;

import java.time.Instant;
import java.util.List;

/**
 * 返回给前端的当前对话，用于展示消息和恢复草稿。
 */
public record AiConversationVO(
  String conversationId,  // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
  List<AiConversationMessage> messages,  // 最近的聊天消息，作为下一轮需求识别的上下文。
  AiTravelRequirements requirements,  // 已收集的旅游需求；尚未确定的字段允许为空。
  AiTravelPlanDraftVO draft,  // 尚未生成行程时为 null。
  Instant updatedAt  // 对话版本时间；前端原样回传，用于识别过时的草稿操作。
) {

  /**
   * 从服务端上下文转换，不向前端返回内部用户 ID。
   */
  public static AiConversationVO from(AiConversationContext context) {
    return new AiConversationVO(
      context.conversationId(),
      context.messages(),
      context.requirements(),
      context.draft(),
      context.updatedAt()
    );
  }
}
