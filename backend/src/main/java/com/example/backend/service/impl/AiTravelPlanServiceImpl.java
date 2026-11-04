package com.example.backend.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.backend.client.AiPlanClient;
import com.example.backend.dto.AiDraftUpdateRequest;
import com.example.backend.dto.AiPlanClientRequest;
import com.example.backend.dto.AiTravelRequirements;
import com.example.backend.entity.ScenicSpot;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.ScenicSpotMapper;
import com.example.backend.service.AiCandidateService;
import com.example.backend.service.AiTravelPlanService;
import com.example.backend.vo.AiPlanClientVO;
import com.example.backend.vo.AiTravelPlanDraftVO;
import com.example.backend.vo.PlanDayVO;
import com.example.backend.vo.PlanItemVO;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 对话行程生成业务：模型调用、草稿校验和结果转换。
 */
@Service
@RequiredArgsConstructor
public class AiTravelPlanServiceImpl implements AiTravelPlanService {

  private final AiCandidateService aiCandidateService;
  private final Validator validator;
  private final AiPlanClient aiPlanClient;
  private final ScenicSpotMapper scenicSpotMapper;

  @Override
  public AiTravelPlanDraftVO generateForConversation(
    // 已收集的旅游需求；尚未确定的字段允许为空。
    AiTravelRequirements requirements,
    // 本轮用户输入，与已保存的历史消息分开传递。
    String message,
    AiPlanClientVO currentDraft
  ) {
    // 入口独立检查，避免内部调用绕过对话流程的需求校验。
    if (requirements == null
      || !validator.validate(requirements).isEmpty()
      || requirements.destination() == null
      || requirements.destination().isBlank()
      || requirements.travelDays() == null
      || requirements.budget() == null
      || requirements.travelerCount() == null
      || requirements.preferences() == null
      || message == null
      || message.isBlank()
      || message.length() > 2000) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST, "生成行程需要完整且合法的旅游需求"
      );
    }

    if (currentDraft != null && !validator.validate(currentDraft).isEmpty()) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST, "当前行程草稿格式不合法"
      );
    }

    String destination = requirements.destination().trim();

    // 自然语言偏好交给模型理解，不强制转换为数据库标签 ID。
    // 候选查询仍限制城市、上架状态和最多 30 个景点。
    var candidates = aiCandidateService.listCandidates(
    // 目的地城市，用于筛选站内候选景点。
      destination
    );

    AiPlanClientRequest clientRequest = new AiPlanClientRequest(
    // 目的地城市，用于筛选站内候选景点。
      destination,
      requirements.travelDays(),
      requirements.budget(),
      requirements.travelerCount(),
      requirements.preferences(),
      message.strip(),
      candidates,
      currentDraft
    );

    // 复用已有的模型调用、候选 ID 校验、上下架复查和草稿转换。
    return generateDraft(clientRequest);
  }

  /**
   * 生成与手动修改共用的内容校验。
   * 先检查字段，再遍历，避免非法输入导致空指针异常。
   */
  @Override
  public void validateDraftContent(
    AiPlanClientVO draft,
    // 旅行天数；生成结果的每日安排数量需要与它一致。
    Integer travelDays,
    HttpStatus errorStatus
  ) {
    if (draft == null || !validator.validate(draft).isEmpty()) {
      throw new BusinessException(
        errorStatus, "行程草稿格式不符合要求"
      );
    }

    if (travelDays == null || travelDays < 1 || travelDays > 7
      || draft.days().size() != travelDays) {
      throw new BusinessException(
        errorStatus, "行程草稿天数不正确"
      );
    }

    List<String> periods = List.of(
      "MORNING", "NOON", "AFTERNOON", "EVENING"
    );

    for (int dayIndex = 0; dayIndex < draft.days().size(); dayIndex++) {
      var day = draft.days().get(dayIndex);

      // 日期编号必须按第 1 天、第 2 天……连续排列。
      if (day.dayNumber() != dayIndex + 1) {
        throw new BusinessException(
          errorStatus, "行程草稿日期顺序不正确"
        );
      }

      // 用列表下标表示时间段先后；每进入新的一天重新从 -1 开始比较。
      // 允许同一时间段有多项活动（下标相等），只拒绝时间段倒退。
      int previousPeriod = -1;

      for (int itemIndex = 0; itemIndex < day.items().size(); itemIndex++) {
        var item = day.items().get(itemIndex);
        int currentPeriod = periods.indexOf(item.timePeriod());

        // 每天序号从 1 连续递增，时间段不能从下午倒退到上午。
        if (item.sortOrder() != itemIndex + 1
          || currentPeriod < 0 || currentPeriod < previousPeriod) {
          throw new BusinessException(
            errorStatus, "行程草稿安排顺序不正确"
          );
        }

        previousPeriod = currentPeriod;
      }
    }
  }

  /**
   * 校验并组装手动修改的草稿。
   * 关联景点必须存在且上架，自定义活动允许不关联景点。
   * 不调用模型，不写入 Redis 或旅游计划表。
   */
  @Override
  public AiTravelPlanDraftVO prepareEditedDraft(
    AiDraftUpdateRequest request
  ) {
    // 服务层独立校验，避免内部调用绕过 Controller 的 @Valid。
    if (request == null || !validator.validate(request).isEmpty()) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST, "草稿基本信息不符合要求"
      );
    }

    AiPlanClientVO content = request.toClientDraft();

    // 复用现有结构、天数、时间段和连续序号校验。
    validateDraftContent(
      content, request.travelDays(), HttpStatus.BAD_REQUEST
    );

    // 手动选择的景点不限于旧候选列表，但必须存在且仍然上架。
    Map<Long, ScenicSpot> spotsById = loadAvailableSpots(
      content,
      HttpStatus.BAD_REQUEST,
      "草稿中的景点已下架或不存在，请重新选择"
    );

    List<PlanDayVO> days = request.days().stream()
      .map(day -> {
        List<PlanItemVO> items = day.items().stream()
          .map(item -> {
            ScenicSpot spot = spotsById.get(item.scenicSpotId());

            // 不接受数据库 ID 或前端伪造的景点名称。
            return new PlanItemVO(
              null,
              item.timePeriod(),
              item.scenicSpotId(),
              item.title().trim(),
              item.note().trim(),
              item.sortOrder(),
              spot == null ? null : spot.getName(),
              spot == null ? null : spot.getCity()
            );
          })
          .toList();

        return new PlanDayVO(
          null,
          day.dayNumber(),
          day.planDate(),
          day.description().trim(),
        // 当天活动列表，顺序和时间段还需业务层进一步校验。
          items
        );
      })
      .toList();

    // 保留用户编辑的日期、目的地和预算。
    return new AiTravelPlanDraftVO(
      request.planName().trim(),
      request.destination().trim(),
      request.startDate(),
      request.travelDays(),
      request.budget(),
      request.description().trim(),
    // 完整每日安排列表；修改草稿也需要返回完整结构。
      days
    );
  }

  /**
   * 模型生成结果除了满足通用规则，还必须使用本次候选景点。
   */
  private void validateDraft(
    AiPlanClientVO draft,
    AiPlanClientRequest request
  ) {
    validateDraftContent(
      draft, request.travelDays(), HttpStatus.BAD_GATEWAY
    );

    Set<Long> candidateIds = request.candidates().stream()
      .map(AiPlanClientRequest.CandidateSpot::id)
      .collect(Collectors.toSet());

    for (var day : draft.days()) {
      for (var item : day.items()) {
        if (item.scenicSpotId() != null
          && !candidateIds.contains(item.scenicSpotId())) {
          throw new BusinessException(
            HttpStatus.BAD_GATEWAY,
            "AI 使用了候选范围以外的景点，请重新生成"
          );
        }
      }
    }
  }

  /**
   * 共用生成流程：调用模型、校验草稿、复查景点状态并转换结果。
   * clientRequest 必须由服务端根据已验证需求和站内候选景点组装。
   */
  private AiTravelPlanDraftVO generateDraft(
    AiPlanClientRequest clientRequest
  ) {
    // 调用模型期间不持有数据库事务。
    AiPlanClientVO draft = aiPlanClient.generate(clientRequest);
    validateDraft(draft, clientRequest);

    // 生成后复查上架状态，不使用生成前的候选快照。
    Map<Long, ScenicSpot> spotsById = loadAvailableSpots(
      draft,
      HttpStatus.CONFLICT,
      "部分景点已下架或不存在，请重新生成行程"
    );

    List<PlanDayVO> days = draft.days().stream()
      .map(day -> {
        List<PlanItemVO> items = day.items().stream()
          .map(item -> {
            ScenicSpot spot = spotsById.get(item.scenicSpotId());

            // 草稿尚未入库，安排 ID 为空；景点名称使用数据库真实值。
            return new PlanItemVO(
              null,
              item.timePeriod(),
              item.scenicSpotId(),
              item.title().trim(),
              item.note().trim(),
              item.sortOrder(),
              spot == null ? null : spot.getName(),
              spot == null ? null : spot.getCity()
            );
          })
          .toList();

        return new PlanDayVO(
          null,
          day.dayNumber(),
          null,
          day.description().trim(),
        // 当天活动列表，顺序和时间段还需业务层进一步校验。
          items
        );
      })
      .toList();

    // 目的地、天数和预算使用原请求，不让模型改写。
    return new AiTravelPlanDraftVO(
      draft.planName().trim(),
      clientRequest.destination(),
      null,
      clientRequest.travelDays(),
      clientRequest.budget(),
      draft.description().trim(),
    // 完整每日安排列表；修改草稿也需要返回完整结构。
      days
    );
  }

  /**
   * 查询草稿关联的景点，要求全部存在且上架。
   * 自定义活动不需要查库，重复景点只查询一次。
   */
  private Map<Long, ScenicSpot> loadAvailableSpots(
    AiPlanClientVO draft,
    HttpStatus errorStatus,
    String errorMessage
  ) {
    List<Long> spotIds = draft.days().stream()
      .flatMap(day -> day.items().stream())
      .map(AiPlanClientVO.Item::scenicSpotId)
      .filter(id -> id != null)
      .distinct()
      .toList();

    Map<Long, ScenicSpot> spotsById = new HashMap<>();

    if (!spotIds.isEmpty()) {
      scenicSpotMapper.selectList(
        Wrappers.<ScenicSpot>lambdaQuery()
          .in(ScenicSpot::getId, spotIds)
          .eq(ScenicSpot::getStatus, "ON_SALE")
      ).forEach(spot -> spotsById.put(spot.getId(), spot));

      if (spotsById.size() != spotIds.size()) {
        throw new BusinessException(errorStatus, errorMessage);
      }
    }

    return spotsById;
  }
}
