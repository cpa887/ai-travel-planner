package com.example.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.backend.dto.PlanDayRequest;
import com.example.backend.service.AiConversationStore;
import com.example.backend.service.TravelPlanService;
import com.example.backend.service.UserService;
import com.example.backend.vo.PlanDayVO;
import com.example.backend.dto.PlanItemRequest;
import com.example.backend.vo.PlanItemVO;
import com.example.backend.dto.TravelPlanRequest;
import com.example.backend.vo.TravelPlanVO;
import com.example.backend.entity.PlanDay;
import com.example.backend.entity.PlanItem;
import com.example.backend.entity.ScenicSpot;
import com.example.backend.entity.TravelPlan;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.PlanDayMapper;
import com.example.backend.mapper.PlanItemMapper;
import com.example.backend.mapper.ScenicSpotMapper;
import com.example.backend.mapper.TravelPlanMapper;
import com.example.backend.util.TextNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class TravelPlanServiceImpl implements TravelPlanService {

  private static final Set<String> TIME_PERIODS = Set.of(
    "MORNING",
    "NOON",
    "AFTERNOON",
    "EVENING"
  );

  private final TravelPlanMapper travelPlanMapper; // 旅游计划Mapper
  private final PlanDayMapper planDayMapper; // 计划天数Mapper
  private final PlanItemMapper planItemMapper; // 计划项目Mapper
  private final ScenicSpotMapper scenicSpotMapper; // 景点Mapper
  private final UserService userService; // 用户服务Mapper
  private final AiConversationStore aiConversationStore;  // 按当前用户 ID 读取服务端保存的 AI 对话。

  @Transactional
  @Override
  public TravelPlanVO create(String username, TravelPlanRequest request) {
    Long userId = userService.getCurrentUserEntity(username).getId();

    if (request == null) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST,
        "请求内容不能为空"
      );
    }

    boolean aiGenerated = request.aiConversationId() != null;   // 提供对话 ID 时，保存内容必须从当前用户的 Redis 草稿读取。

    if (!aiGenerated && request.aiConversationUpdatedAt() != null) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST,
        "提供对话更新时间时必须同时提供对话 ID"
      );
    }

    if (aiGenerated) {
      request = resolveAiDraft(userId, request);
    }

    validateRequest(request);   // 手动计划和 AI 草稿继续复用现有校验。

    // AI 草稿生成后，景点可能已经下架，因此保存前再次检查。
    if (aiGenerated) {
      var scenicSpotIds = request.days().stream()
        .flatMap(day -> day.items().stream())
        .map(PlanItemRequest::scenicSpotId)
        .filter(id -> id != null)
        .distinct()
        .toList();

      for (Long scenicSpotId : scenicSpotIds) {
        ScenicSpot spot = scenicSpotMapper.selectById(scenicSpotId);
        if (spot == null || !"ON_SALE".equals(spot.getStatus())) {
          throw new BusinessException(
            HttpStatus.BAD_REQUEST,
            "景点已下架或不存在，请通过聊天调整后再保存"
          );
        }
      }
    }

    TravelPlan plan = new TravelPlan();
    copyPlanFields(plan, request);
    plan.setUserId(userId);

    travelPlanMapper.insert(plan);
    saveDays(plan.getId(), request);

    return getMyPlan(username, plan.getId());
  }

  /**
   * 保存计划天数和项目。
   */
  private void saveDays(Long planId, TravelPlanRequest request) {
    if (request.days() == null) {
      return;
    }

    for (PlanDayRequest dayRequest : request.days()) {
      PlanDay day = new PlanDay();
      day.setPlanId(planId);
      day.setDayNumber(dayRequest.dayNumber());
      day.setPlanDate(dayRequest.planDate());
      day.setDescription(TextNormalizer.trimToNull(dayRequest.description()));

      planDayMapper.insert(day);

      if (dayRequest.items() == null) {
        continue;
      }

      for (PlanItemRequest itemRequest : dayRequest.items()) {
        PlanItem item = new PlanItem();
        item.setPlanDayId(day.getId());
        item.setTimePeriod(itemRequest.timePeriod());
        item.setScenicSpotId(itemRequest.scenicSpotId());
        item.setTitle(TextNormalizer.trimToNull(itemRequest.title()));
        item.setNote(TextNormalizer.trimToNull(itemRequest.note()));
        item.setSortOrder(
          itemRequest.sortOrder() == null ? 1 : itemRequest.sortOrder()
        );

        planItemMapper.insert(item);
      }
    }
  }

  @Override
  public List<TravelPlanVO> listMyPlans(String username) {
    Long userId = userService.getCurrentUserEntity(username).getId();

    // 只查询当前用户的计划，按更新时间倒序排列。
    LambdaQueryWrapper<TravelPlan> wrapper = Wrappers.<TravelPlan>lambdaQuery()
      .eq(TravelPlan::getUserId, userId)
      .orderByDesc(TravelPlan::getUpdatedAt);

    // 查询计划主表数据。
    List<TravelPlan> plans = travelPlanMapper.selectList(wrapper);

    // 转换为列表响应，不加载每日安排。
    return plans.stream()
      .map(plan -> toResponse(plan, false))
      .toList();
  }

  @Override
  public TravelPlanVO getMyPlan(String username, Long planId) {
    TravelPlan plan = findOwnedPlan(username, planId);
    return toResponse(plan, true);
  }

  @Transactional
  @Override
  public TravelPlanVO update(String username, Long planId, TravelPlanRequest request) {
    TravelPlan plan = findOwnedPlan(username, planId);

    validateRequest(request);
    copyPlanFields(plan, request);

    travelPlanMapper.updateById(plan);

    // plan_day 删除后，plan_item 会由外键 ON DELETE CASCADE 自动删除。
    planDayMapper.delete(
      Wrappers.<PlanDay>lambdaQuery()
        .eq(PlanDay::getPlanId, planId)
    );

    saveDays(planId, request);

    return toResponse(plan, false);
  }

  @Transactional
  @Override
  public void delete(String username, Long planId) {
    TravelPlan plan = findOwnedPlan(username, planId);
    travelPlanMapper.deleteById(plan.getId());
  }


  /**
   * 将计划转换为响应对象。
   */
  private TravelPlanVO toResponse(TravelPlan plan, boolean includeDays) {
    // 列表查询不加载每日安排，详情查询才继续组装。
    if (!includeDays) {
      return TravelPlanVO.from(plan, List.of());
    }

    // 1. 查询计划的全部日期，按第几天排序。
    List<PlanDay> planDays = planDayMapper.selectList(
      Wrappers.<PlanDay>lambdaQuery()
        .eq(PlanDay::getPlanId, plan.getId())
        .orderByAsc(PlanDay::getDayNumber)
    );

    List<PlanDayVO> days = new ArrayList<>();
    Set<Long> scenicSpotIds = new HashSet<>();

    // 2. 查询每天的行程，同时收集需要查询的景点 ID。
    for (PlanDay day : planDays) {
      List<PlanItem> planItems = planItemMapper.selectList(
        Wrappers.<PlanItem>lambdaQuery()
          .eq(PlanItem::getPlanDayId, day.getId())
          .orderByAsc(PlanItem::getSortOrder)
          .orderByAsc(PlanItem::getId)
      );

      List<PlanItemVO> items = new ArrayList<>();

      for (PlanItem item : planItems) {
        items.add(PlanItemVO.from(item));

        // 自定义活动可以没有景点；Set 自动去重。
        if (item.getScenicSpotId() != null) {
          scenicSpotIds.add(item.getScenicSpotId());
        }
      }

      days.add(PlanDayVO.from(day, items));
    }

    // 没有关联景点时，无需继续查询和补充信息。
    if (scenicSpotIds.isEmpty()) {
      return TravelPlanVO.from(plan, days);
    }

    // 3. 批量查询关联景点，按 ID 保存，方便后面查找。
    // 允许回显已下架的历史景点，也不会增加浏览量。
    List<ScenicSpot> spots = scenicSpotMapper.selectList(
      Wrappers.<ScenicSpot>lambdaQuery()
        .in(ScenicSpot::getId, scenicSpotIds)
    );

    Map<Long, ScenicSpot> spotsById = new HashMap<>();
    for (ScenicSpot spot : spots) {
      spotsById.put(spot.getId(), spot);
    }

    // 4. 给行程补充景点信息，重新组装每日响应对象。
    List<PlanDayVO> completedDays = new ArrayList<>();

    for (PlanDayVO day : days) {
      List<PlanItemVO> completedItems = new ArrayList<>();

      for (PlanItemVO item : day.items()) {
        ScenicSpot spot = spotsById.get(item.scenicSpotId());
        completedItems.add(PlanItemVO.from(item, spot));
      }

      completedDays.add(PlanDayVO.from(day, completedItems));
    }

    return TravelPlanVO.from(plan, completedDays);
  }

  /**
   * 从当前用户的对话中读取已验证草稿，转换成普通计划保存结构。
   */
  private TravelPlanRequest resolveAiDraft(
    Long userId,
    TravelPlanRequest request
  ) {
    if (request.aiConversationUpdatedAt() == null) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST,
        "保存 AI 草稿时必须提供对话更新时间"
      );
    }

    // userId 来自登录账号，不能由前端指定。
    var context = aiConversationStore.get(
      userId,
      request.aiConversationId().toString()
    );

    // 页面看到的版本已经过时，先让用户重新读取并确认。
    if (!request.aiConversationUpdatedAt().equals(context.updatedAt())) {
      throw new BusinessException(
        HttpStatus.CONFLICT,
        "对话已更新，请重新读取并确认草稿后再保存"
      );
    }

    var draft = context.draft();
    if (draft == null) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST,
        "当前对话还没有可保存的行程草稿"
      );
    }

    // 只使用 Redis 中的草稿内容，不使用前端提交的同名计划字段。
    var days = draft.days().stream()
      .map(day -> new PlanDayRequest(
        day.dayNumber(),
        day.planDate(),
        day.description(),
        day.items().stream()
          .map(item -> new PlanItemRequest(
            item.timePeriod(),
            item.scenicSpotId(),
            item.title(),
            item.note(),
            item.sortOrder()
          ))
          .toList()
      ))
      .toList();

    return new TravelPlanRequest(
      draft.planName(),
      draft.destination(),
      draft.startDate(),
      draft.travelDays(),
      draft.budget(),
      draft.description(),
      days
    );
  }

  /**
   * 复制计划字段。
   */
  private void copyPlanFields(TravelPlan plan, TravelPlanRequest request) {
    plan.setPlanName(TextNormalizer.trimToNull(request.planName()));
    plan.setDestination(TextNormalizer.trimToNull(request.destination()));
    plan.setStartDate(request.startDate());
    plan.setTravelDays(request.travelDays());
    plan.setBudget(request.budget());
    plan.setDescription(TextNormalizer.trimToNull(request.description()));
  }

  /**
   * 查询当前用户自己的某份计划。
   */
  private TravelPlan findOwnedPlan(String username, Long planId) {
    Long userId = userService.getCurrentUserEntity(username).getId();

    TravelPlan plan = travelPlanMapper.selectOne(
      Wrappers.<TravelPlan>lambdaQuery()
        .eq(TravelPlan::getId, planId)
        .eq(TravelPlan::getUserId, userId)
    );

    if (plan == null) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "旅游计划不存在");
    }

    return plan;
  }

  /**
   * 验证请求内容。
   */
  private void validateRequest(TravelPlanRequest request) {
    if (request == null) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "请求内容不能为空");
    }

    if (!TextNormalizer.hasEffectiveText(request.planName())) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "计划名称不能为空");
    }

    if (!TextNormalizer.hasEffectiveText(request.destination())) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "目的地不能为空");
    }

    if (request.travelDays() == null || request.travelDays() <= 0) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "出行天数必须大于 0");
    }

    if (request.budget() != null && request.budget().signum() < 0) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "预算不能小于 0");
    }

    if (request.days() == null) {
      return;
    }

    for (PlanDayRequest dayRequest : request.days()) {
      if (dayRequest == null
        || dayRequest.dayNumber() == null
        || dayRequest.dayNumber() <= 0
        || dayRequest.dayNumber() > request.travelDays()) {
        throw new BusinessException(HttpStatus.BAD_REQUEST, "每日安排的天数编号无效");
      }

      if (dayRequest.items() == null) {
        continue;
      }

      for (PlanItemRequest itemRequest : dayRequest.items()) {
        validateItem(itemRequest);
      }
    }
  }

  /**
   * 验证行程项目。
   */
  private void validateItem(PlanItemRequest itemRequest) {
    if (itemRequest == null) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "行程项目不能为空");
    }

    if (!TIME_PERIODS.contains(itemRequest.timePeriod())) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "时间段不合法");
    }

    if (!TextNormalizer.hasEffectiveText(itemRequest.title())) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "行程标题不能为空");
    }

    if (itemRequest.sortOrder() != null && itemRequest.sortOrder() <= 0) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "行程顺序必须大于 0");
    }

    if (itemRequest.scenicSpotId() != null) {
      ScenicSpot scenicSpot = scenicSpotMapper.selectById(itemRequest.scenicSpotId());
      if (scenicSpot == null) {
        throw new BusinessException(HttpStatus.BAD_REQUEST, "关联的景点不存在");
      }
    }
  }

}
