package com.example.backend.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

/**
 * Python AI 服务返回的内部结果。
 * Java 校验后，再组装成返回给前端的 AiTravelPlanDraftVO。
 */
public record AiPlanClientVO(
  @NotBlank
  @Size(max = 100)
  String planName,  // 行程名称，与整体行程说明分开保存。

  @NotNull
  @Size(max = 2000)
  String description,  // 说明文本；具体表示整份计划或当前一天的安排说明，由所在结构决定。

  @NotNull
  @Size(min = 1, max = 7)
  List<@NotNull @Valid Day> days  // 完整每日安排列表；修改草稿也需要返回完整结构。
) {

  /** 一天的安排，与 Python 的 DraftDay 对齐。 */
  public record Day(
    @NotNull
    @Min(1)
    @Max(7)
    Integer dayNumber,    // 第几天，从 1 开始连续编号。

    @NotNull
    @Size(max = 1000)
    String description,    // 说明文本；具体表示整份计划或当前一天的安排说明，由所在结构决定。

    @NotNull
    @Size(min = 1, max = 8)
    List<@NotNull @Valid Item> items    // 当天活动列表，顺序和时间段还需业务层进一步校验。
  ) {
  }

  /** 一项活动，与 Python 的 DraftItem 对齐。 */
  public record Item(
    @NotNull
    @Pattern(regexp = "MORNING|NOON|AFTERNOON|EVENING")
    String timePeriod,    // 活动时间段，只允许上午、中午、下午、晚上对应的枚举字符串。

    @Positive
    Long scenicSpotId,    // 自定义活动允许为空；关联景点时，ID 必须为正数。

    @NotBlank
    @Size(max = 200)
    String title,    // 活动标题，可表示候选景点游览或午餐、休息等自定义活动。

    @NotNull
    @Size(max = 1000)
    String note,    // 本项活动的具体安排或注意事项；可为空字符串。

    @NotNull
    @Min(1)
    @Max(8)
    Integer sortOrder    // 当天所有活动的连续序号，不是某个时间段内部的序号。
  ) {
  }
}
