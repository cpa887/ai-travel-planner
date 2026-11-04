package com.example.backend.dto;

import com.example.backend.vo.AiTravelPlanDraftVO;

import java.time.Instant;
import java.util.List;

/**
 * 一次 AI 对话的完整上下文，由 Spring Boot 创建和维护。
 * 仅用于服务端存储，不作为前端提交的请求对象。
 */
public record AiConversationContext(
  String conversationId,  // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
  Long userId, // 从当前登录账号获取，不接受前端指定。
  List<AiConversationMessage> messages,// 最近的对话消息，后续保存时最多保留 20 条。
  AiTravelRequirements requirements,// 已识别的需求，其中尚未确定的字段允许为 null。
  AiTravelPlanDraftVO draft,// 草稿结构；尚未生成时为 null。
  Instant updatedAt// 最后一次成功保存上下文的时间。
) {
}
