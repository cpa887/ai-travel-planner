package com.example.backend.vo;

import java.time.Instant;

/**
 * SSE 事件的 data 内容，不套用 Result。
 * 事件名称由 SSE 的 event 字段指定：
 * start、progress、delta、complete、error、heartbeat。
 * 当前事件用不到的字段填写 null。
 */
public record AiStreamEventVO(
  // 当前对话 ID，便于前端确认事件属于哪个对话。
  String conversationId,

  // progress：固定阶段提示；delta：已验证回复的文本片段；
  // error：安全错误提示；其他事件可为空。
  String message,

  // 仅 complete 使用，返回 Redis 更新成功后的版本。
  // 前端必须原样保存，不转换为精度更低的时间值。
  Instant updatedAt,

  // 仅 complete 使用，表示更新后的对话是否存在草稿。
  // 使用 Boolean，让其他事件可以填写 null。
  Boolean hasDraft,

  // 仅 error 使用，提供稳定的错误码，不放内部异常信息。
  String code
) {
}
