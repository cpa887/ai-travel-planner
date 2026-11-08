package com.example.backend.dto;

import com.example.backend.vo.AiPlanClientVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * Java 发给 Python AI 服务的内部生成旅游计划请求。
 * 由后端组装，不直接接收前端提交的数据。
 */
public record AiPlanClientRequest(
  String destination,  // 目的地城市，用于筛选站内候选景点。
  Integer travelDays,  // 旅行天数；生成结果的每日安排数量需要与它一致。
  BigDecimal budget,  // 所有同行人员整趟旅行的人民币总预算，不是人均预算。
  Integer travelerCount,  // 出行人数，用于模型理解同行规模和总预算。
  List<String> preferences,       // 旅游偏好，允许用户明确表示无特别偏好。
  String additionalRequirements, // 本轮生成或修改要求。
  List<CandidateSpot> candidates, // 后端筛选出的已上架景点，最多30个。
  AiPlanClientVO currentDraft     // 首次生成为空，修改时传入当前草稿。
) {

  /**
   * 模型规划所需的景点资料。
   * 字段名与 Python 的 CandidateSpot 保持一致。
   */
  public record CandidateSpot(
    Long id,    // 候选景点的真实数据库 ID，供生成结果引用和后端校验。
    String name,    // 数据库中的景点名称，提供给模型理解候选内容。
    String city,    // 景点所属城市，与目的地城市筛选结果对应。
    String category,          // 无分类时传 null。
    List<String> tags,        // 无标签时传空列表。
    String openingHours,     // 未提供时传 null。
    Integer suggestedMinutes // 建议游玩时长，单位为分钟。
  ) {
  }
}
