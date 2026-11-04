package com.example.backend.service.impl;

import com.example.backend.client.AiPlanClient;
import com.example.backend.dto.*;
import com.example.backend.exception.BusinessException;
import com.example.backend.service.AiConversationService;
import com.example.backend.service.AiConversationStore;
import com.example.backend.service.AiTravelPlanService;
import com.example.backend.service.UserService;
import com.example.backend.util.TextNormalizer;
import com.example.backend.vo.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 管理当前用户的 AI 对话。
 */
@Service
@RequiredArgsConstructor
public class AiConversationServiceImpl implements AiConversationService {

  private final UserService userService;
  private final AiConversationStore conversationStore;
  private final AiPlanClient aiPlanClient;
  private final AiTravelPlanService aiTravelPlanService;

  @Override
  public AiConversationVO create(String username) {
    Long userId = userService.getCurrentUserEntity(username).getId();    // 沿用现有业务的身份查询方式，不接受前端指定用户 ID。

    AiConversationContext context = new AiConversationContext(
      UUID.randomUUID().toString(),
      userId,
      List.of(),
      new AiTravelRequirements(null, null, null, null, null),
      null,
      Instant.now()
    );

    // Redis 保存成功后，才向前端返回新对话。
    conversationStore.save(context);
    return AiConversationVO.from(context);
  }

  @Override
  public AiConversationVO get(String username, String conversationId) {
    Long userId = userService.getCurrentUserEntity(username).getId();

    // 存储层按用户 ID 和对话 ID 查询，并检查归属。
    AiConversationContext context = conversationStore.get(
      userId, conversationId
    );

    return AiConversationVO.from(context);
  }

  @Override
  public void delete(String username, String conversationId) {
    Long userId = userService.getCurrentUserEntity(username).getId();
    // 即使传入别人的对话 ID，也不会删除别人的 Key。
    conversationStore.delete(userId, conversationId);
  }

  @Override
  public AiConversationVO sendMessage(
    String username,
    String conversationId, // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
    String message,    // 本轮用户输入，与已保存的历史消息分开传递。
    Consumer<String> progress
  ) {
    // 对话业务入口供 SSE 服务调用；只有整轮处理成功才替换 Redis 上下文。
    // 服务层也检查正文，避免内部调用绕过 Controller 校验。
    if (!TextNormalizer.hasEffectiveText(message) || message.length() > 2000) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST, "消息不能为空，且不能超过 2000 字符"
      );
    }

    Long userId = userService.getCurrentUserEntity(username).getId();
    AiConversationContext context = conversationStore.get(
      userId, conversationId
    );

    String content = message.strip();
    progress.accept("正在理解你的需求");// 在调用 Python 前通知当前处理阶段。
    AiConversationAnalyzeVO analysis = analyzeMessage(context, content);

    return switch (analysis.action()) {
      case "CLARIFY" -> saveTurn(
        context,
        content,
        analysis.reply(),
        analysis.requirements(),
        context.draft() // 追问时保留已有草稿。
      );

      case "REPLY" -> saveTurn(
        context,
        content,
        analysis.reply(),
        context.requirements(), // 普通说明不改动已收集的需求。
        context.draft()
      );

      case "GENERATE", "MODIFY", "REGENERATE" -> {
        // 只有修改行程才传入旧草稿。
        // 重新生成使用已识别需求重新规划，但此时不清空 Redis 旧草稿。
        AiPlanClientVO currentDraft = "MODIFY".equals(analysis.action())
          ? toClientDraft(context.draft())
          : null;

        progress.accept("正在查询景点并生成、校验行程草稿");// 新增：在查询景点、生成和校验草稿前通知当前阶段。

        AiTravelPlanDraftVO draft = aiTravelPlanService.generateForConversation(
          analysis.requirements(),
          content,
          currentDraft
        );

        // 仅修改已有行程时保留手动日期。
        // 首次生成和重新生成仍沿用原来的日期为空规则。
        if ("MODIFY".equals(analysis.action())) {
          draft = preserveDraftDates(context.draft(), draft);
        }

        // 只有生成和二次校验都成功，才返回完成提示。
        String reply = switch (analysis.action()) {
          case "MODIFY" ->
            "已更新行程草稿，请查看。确认后可保存为我的旅游计划。";
          case "REGENERATE" ->
            "已重新生成行程草稿，请查看。确认后可保存为我的旅游计划。";
          default ->
            "行程草稿已生成，请查看。确认后可保存为我的旅游计划。";
        };

        // 复用原子比较替换；生成失败不会执行到这里。
        yield saveTurn(
          context,
          content,
          reply,
          analysis.requirements(),
          draft
        );
      }

      default -> throw new BusinessException(
        HttpStatus.BAD_GATEWAY, "AI 返回了无法识别的操作，请重试"
      );
    };
  }

  @Override
  public AiConversationVO updateDraft(
    String username,
    // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
    String conversationId,
    AiDraftUpdateRequest request
  ) {
    if (request == null || request.updatedAt() == null) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST, "保存草稿时必须提供对话更新时间"
      );
    }

    Long userId = userService.getCurrentUserEntity(username).getId();

    // 使用登录用户读取对话，存储层同时检查归属。
    AiConversationContext previous = conversationStore.get(
      // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
      userId, conversationId
    );

    // 先拒绝旧页面提交，避免覆盖聊天中刚生成或修改的草稿。
    if (!request.updatedAt().equals(previous.updatedAt())) {
      throw new BusinessException(
        HttpStatus.CONFLICT, "对话已更新，请重新读取草稿后再保存"
      );
    }

    if (previous.draft() == null) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST, "当前对话没有可修改的草稿"
      );
    }

    // 完成结构、天数、顺序和景点上架检查后，才准备更新上下文。
    AiTravelPlanDraftVO draft =
      aiTravelPlanService.prepareEditedDraft(request);

    var oldRequirements = previous.requirements();

    // 手动修改目的地、天数和预算后，同步需求，避免下一轮 AI 使用旧值。
    // 人数和偏好不在编辑表单中，继续保留原值。
    AiTravelRequirements requirements = new AiTravelRequirements(
      draft.destination(),
      draft.travelDays(),
      draft.budget(),
      oldRequirements == null ? null : oldRequirements.travelerCount(),
      oldRequirements == null ? null : oldRequirements.preferences()
    );

    Instant updatedAt = Instant.now();
    // 保证此次成功修改使用一个更新的版本。
    if (!updatedAt.isAfter(previous.updatedAt())) {
      updatedAt = previous.updatedAt().plusNanos(1);
    }

    AiConversationContext updated = new AiConversationContext(
      previous.conversationId(),
      previous.userId(),
      previous.messages(), // 手动保存不新增或删除聊天消息。
    // 已收集的旅游需求；尚未确定的字段允许为空。
      requirements,
      draft,
    // 对话版本时间；前端原样回传，用于识别过时的草稿操作。
      updatedAt
    );

    // 复用 Lua 原子比较替换。
    // 校验期间发生聊天更新、删除或过期，也会返回 409。
    conversationStore.replace(previous, updated);

    return AiConversationVO.from(updated);
  }

  @Override
  public AiConversationVO deleteDraft(
    String username,
    String conversationId,
    Instant expectedUpdatedAt
  ) {
    if (expectedUpdatedAt == null) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST, "删除草稿时必须提供对话更新时间"
      );
    }

    Long userId = userService.getCurrentUserEntity(username).getId();

    // 按当前登录用户读取，不能操作其他用户的对话。
    AiConversationContext previous = conversationStore.get(
      userId, conversationId
    );

    // 防止旧页面删除聊天中刚生成的新草稿。
    if (!expectedUpdatedAt.equals(previous.updatedAt())) {
      throw new BusinessException(
        HttpStatus.CONFLICT, "对话已更新，请重新读取草稿后再删除"
      );
    }

    if (previous.draft() == null) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST, "当前对话没有可删除的草稿"
      );
    }

    Instant updatedAt = Instant.now();
    if (!updatedAt.isAfter(previous.updatedAt())) {
      updatedAt = previous.updatedAt().plusNanos(1);
    }

    AiConversationContext updated = new AiConversationContext(
      previous.conversationId(),
      previous.userId(),
      previous.messages(),     // 保留聊天记录。
      previous.requirements(), // 保留需求，之后可以直接重新生成。
      null,                    // 只清空草稿。
      updatedAt    // 对话版本时间；前端原样回传，用于识别过时的草稿操作。
    );

    // 不删除 Redis Key；原子检查期间发生的并发变化仍返回 409。
    conversationStore.replace(previous, updated);

    return AiConversationVO.from(updated);
  }

  /**
   * AI 修改安排时，保留用户在编辑页填写的日期。
   * 按“第几天”匹配；新增的天数暂不填写日期，避免自行推算。
   */
  private AiTravelPlanDraftVO preserveDraftDates(
    AiTravelPlanDraftVO previous,
    AiTravelPlanDraftVO generated
  ) {
    if (previous == null) {
      return generated;
    }

    List<PlanDayVO> days = generated.days().stream()
      .map(day -> {
        var previousDay = previous.days().stream()
          .filter(oldDay -> oldDay.dayNumber().equals(day.dayNumber()))
          .findFirst()
          .orElse(null);

        return new PlanDayVO(
          day.id(),
          day.dayNumber(),
          previousDay == null ? null : previousDay.planDate(),
          day.description(),
          day.items()
        );
      })
      .toList();

    return new AiTravelPlanDraftVO(
      generated.planName(),
      generated.destination(),
      previous.startDate(),
      generated.travelDays(),
      generated.budget(),
      generated.description(),
    // 完整每日安排列表；修改草稿也需要返回完整结构。
      days
    );
  }

  /**
   * 将当前草稿转换成 Python 接受的结构，不修改原草稿。
   */
  private AiPlanClientVO toClientDraft(AiTravelPlanDraftVO draft) {
    if (draft == null) {
      return null;
    }

    List<AiPlanClientVO.Day> days = draft.days().stream()
      .map(day -> {
        List<AiPlanClientVO.Item> items = day.items().stream()
          .map(item -> new AiPlanClientVO.Item(
            item.timePeriod(),
            item.scenicSpotId(),
            item.title(),
            item.note(),
            item.sortOrder()
          ))
          .toList();

        return new AiPlanClientVO.Day(
          day.dayNumber(),
          day.description(),
        // 当天活动列表，顺序和时间段还需业务层进一步校验。
          items
        );
      })
      .toList();

    return new AiPlanClientVO(
      draft.planName(),
      draft.description(),
    // 完整每日安排列表；修改草稿也需要返回完整结构。
      days
    );
  }

  /**
   * 根据服务端上下文识别本轮需求。
   * 识别或校验失败时抛出异常，不保存上下文。
   */
  private AiConversationAnalyzeVO analyzeMessage(
    AiConversationContext context,
    // 本轮用户输入，与已保存的历史消息分开传递。
    String message
  ) {
    AiConversationAnalyzeRequest request = new AiConversationAnalyzeRequest(
      context.messages(),
      context.requirements(),
    // 本轮用户输入，与已保存的历史消息分开传递。
      message,
      toClientDraft(context.draft())
    );

    // 客户端负责 HTTP 调用和返回字段校验。
    AiConversationAnalyzeVO result = aiPlanClient.analyze(request);

    // 业务层继续检查缺失项、动作与当前草稿是否一致。
    validateAnalysis(result, context);

    return result;
  }

  /**
   * 保存处理成功的一轮对话。
   * requirements 和 draft 必须已经完成本轮校验。
   */
  private AiConversationVO saveTurn(
    AiConversationContext previous,
    // 本轮用户输入，与已保存的历史消息分开传递。
    String message,
    String reply,
    // 已收集的旅游需求；尚未确定的字段允许为空。
    AiTravelRequirements requirements,
    AiTravelPlanDraftVO draft
  ) {
    // 复制历史消息，不能修改 previous，否则会影响并发比较。
    // 旧上下文随后还要用于 Redis 的比较替换，因此必须复制列表后追加，不能原地改旧列表。
    List<AiConversationMessage> messages =
      new ArrayList<>(previous.messages());

    messages.add(new AiConversationMessage("user", message));
    messages.add(new AiConversationMessage("assistant", reply));

    // 每轮追加两条消息，只保留最近 20 条，并创建独立列表。
    int startIndex = Math.max(0, messages.size() - 20);
    List<AiConversationMessage> recentMessages = List.copyOf(
      messages.subList(startIndex, messages.size())
    );

    AiConversationContext updated = new AiConversationContext(
      previous.conversationId(),
      previous.userId(),
      recentMessages,
    // 已收集的旅游需求；尚未确定的字段允许为空。
      requirements,
      draft,
      Instant.now()
    );

    // 原对话已变化、被删除或过期时，拒绝覆盖。
    conversationStore.replace(previous, updated);

    return AiConversationVO.from(updated);
  }

  /**
   * 根据实际需求计算缺失项，字段名与 Python 保持一致。
   */
  private List<String> findMissingFields(AiTravelRequirements requirements) {
    List<String> missing = new ArrayList<>();

    // 空白目的地也视为未提供。
    if (requirements.destination() == null
      || requirements.destination().isBlank()) {
      missing.add("destination");
    }

    if (requirements.travelDays() == null) {
      missing.add("travelDays");
    }

    // 0 元是明确提供的预算，只有 null 才表示未知。
    if (requirements.budget() == null) {
      missing.add("budget");
    }

    if (requirements.travelerCount() == null) {
      missing.add("travelerCount");
    }

    // 空列表表示用户明确没有特别偏好，不属于缺失。
    if (requirements.preferences() == null) {
      missing.add("preferences");
    }

    return missing;
  }

  /**
   * 在客户端完成字段校验后，继续检查缺失项和动作是否一致。
   */
  private void validateAnalysis(AiConversationAnalyzeVO result, AiConversationContext context) {
    List<String> actualMissing = findMissingFields(result.requirements());
    var reportedMissing = new HashSet<>(result.missingFields());

    // 缺失项必须与实际需求一致，且不能重复。
    if (!reportedMissing.equals(new HashSet<>(actualMissing))
      || reportedMissing.size() != result.missingFields().size()) {
      throw new BusinessException(
        HttpStatus.BAD_GATEWAY, "AI 返回的需求缺失信息不一致，请重试"
      );
    }

    String action = result.action();

    // 即使模型要求生成或修改，需求不完整也不能放行。
    // 生成、修改和重新生成都必须具备完整需求。
    if (("GENERATE".equals(action)
      || "MODIFY".equals(action)
      || "REGENERATE".equals(action))
      && !actualMissing.isEmpty()) {
      throw new BusinessException(
        HttpStatus.BAD_GATEWAY, "AI 尚未收集完整旅游需求，请重试"
      );
    }

    if ("MODIFY".equals(action) && context.draft() == null) {
      throw new BusinessException(
        HttpStatus.BAD_GATEWAY, "当前没有可修改的行程草稿，请重试"
      );
    }

    if ("GENERATE".equals(action) && context.draft() != null) {
      throw new BusinessException(
        HttpStatus.BAD_GATEWAY, "已有草稿时应按修改流程处理，请重试"
      );
    }
  }
}
