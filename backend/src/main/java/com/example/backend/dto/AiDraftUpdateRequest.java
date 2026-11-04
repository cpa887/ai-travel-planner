package com.example.backend.dto;

import com.example.backend.vo.AiPlanClientVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 手动修改当前对话的临时草稿。
 * 仅更新 Redis，不创建正式旅游计划，也不调用模型。
 */
public record AiDraftUpdateRequest(
  @NotNull
  Instant updatedAt,  // 原样传回读取对话时的更新时间，用于识别旧页面提交。

  @NotBlank
  @Size(max = 100)
  // 行程名称，与整体行程说明分开保存。
  String planName,

  @NotBlank
  @Size(max = 100)
  // 目的地城市，用于筛选站内候选景点。
  String destination,

  LocalDate startDate,  // 出发日期可以暂不确定。

  @NotNull
  @Min(1)
  @Max(7)
  Integer travelDays,  // 与当前 AI 需求和草稿的天数范围一致。

  @NotNull
  @DecimalMin("0")
  @Digits(integer = 10, fraction = 2)
  // 所有同行人员整趟旅行的人民币总预算，不是人均预算。
  BigDecimal budget,

  @NotNull
  @Size(max = 2000)
  // 说明文本；具体表示整份计划或当前一天的安排说明，由所在结构决定。
  String description,

  @NotNull
  @Size(min = 1, max = 7)
  List<@NotNull @Valid PlanDayRequest> days  // 复用现有每日安排请求，不重复定义行程项目字段。
) {
  /**
   * 转换为共用校验结构，不调用 Python。
   * 保留非法空值，让校验器明确拒绝，避免转换时出现空指针异常。
   */
  public AiPlanClientVO toClientDraft() {
    var draftDays = days == null ? null : days.stream()
      .map(day -> {
        if (day == null) {
          return null;
        }

        var draftItems = day.items() == null ? null : day.items().stream()
          .map(item -> item == null ? null : new AiPlanClientVO.Item(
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
          draftItems
        );
      })
      .toList();

    return new AiPlanClientVO(
    // 行程名称，与整体行程说明分开保存。
      planName,
    // 说明文本；具体表示整份计划或当前一天的安排说明，由所在结构决定。
      description,
      draftDays
    );
  }
}
