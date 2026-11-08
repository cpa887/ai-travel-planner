package com.example.backend.vo;

import com.example.backend.dto.AiTravelRequirements;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Python 返回的需求识别结果。
 * Java 校验后，再决定追问、生成、修改或普通回复。
 */
public record AiConversationAnalyzeVO(
  @NotNull
  @Pattern(regexp = "CLARIFY|GENERATE|MODIFY|REGENERATE|REPLY")
  String action,  // 本轮处理动作：追问、普通回复、首次生成、修改或重新生成。

  @NotBlank
  @Size(max = 2000)
  String reply,  // 面向用户的正式回复，不包含模型思考过程。

  @NotNull
  @Valid
  AiTravelRequirements requirements, // 合并本轮输入后的完整需求。

  @NotNull
  @Size(max = 5)
  List<
    @NotNull
    @Pattern(
      regexp = "destination|travelDays|budget|travelerCount|preferences"
    )
      String
    > missingFields  // 没有缺失项时返回空列表，不能返回 null。

) {
}
