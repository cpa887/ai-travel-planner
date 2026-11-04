package com.example.backend.dto;

import com.example.backend.vo.AiPlanClientVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Java 发给 Python 的需求识别请求。
 * 由服务端组装，不直接接收前端提交的历史或草稿。
 */
public record AiConversationAnalyzeRequest(
  // 从 Redis 读取的历史，不包含本次新消息。
  @NotNull
  @Size(max = 20)
  List<@NotNull @Valid AiConversationMessage> messages,

  // 对象不能为空，但其中尚未识别的需求字段可以为 null。
  @NotNull
  @Valid
  AiTravelRequirements requirements,

  @NotBlank
  @Size(max = 2000)
  // 本轮用户输入，与已保存的历史消息分开传递。
  String message,

  // Python 对应的精简草稿结构；没有草稿时为 null。
  @Valid
  AiPlanClientVO draft
) {
}
