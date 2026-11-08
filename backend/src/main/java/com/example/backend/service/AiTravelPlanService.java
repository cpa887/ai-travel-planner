package com.example.backend.service;

import com.example.backend.dto.AiDraftUpdateRequest;
import com.example.backend.dto.AiTravelRequirements;
import com.example.backend.vo.AiPlanClientVO;
import com.example.backend.vo.AiTravelPlanDraftVO;
import org.springframework.http.HttpStatus;


/**
 * AI 旅游行程推荐业务接口。
 */
public interface AiTravelPlanService {

  /**
   * 根据完整对话需求生成或修改草稿，不保存旅游计划。
   */
  AiTravelPlanDraftVO generateForConversation(AiTravelRequirements requirements, String message, AiPlanClientVO currentDraft);

  /**
   * 校验草稿结构、天数和安排顺序，不调用模型、不写入数据。
   * 模型返回错误使用 502，用户提交错误使用 400。
   */
  void validateDraftContent(
    AiPlanClientVO draft,
    // 旅行天数；生成结果的每日安排数量需要与它一致。
    Integer travelDays,
    HttpStatus errorStatus
  );

  /**
   * 校验手动修改并组装草稿，不调用模型、不保存数据。
   */
  AiTravelPlanDraftVO prepareEditedDraft(AiDraftUpdateRequest request);
}
