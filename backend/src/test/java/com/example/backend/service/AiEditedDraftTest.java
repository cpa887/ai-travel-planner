package com.example.backend.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.backend.client.AiPlanClient;
import com.example.backend.dto.*;
import com.example.backend.entity.ScenicSpot;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.ScenicSpotMapper;
import com.example.backend.service.impl.AiTravelPlanServiceImpl;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.*;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 手动草稿使用真实字段校验，景点查询模拟，不访问真实服务。 */
class AiEditedDraftTest {
  private static ValidatorFactory factory;
  private final AiCandidateService candidates = mock(AiCandidateService.class);
  private final AiPlanClient client = mock(AiPlanClient.class);
  private final ScenicSpotMapper spots = mock(ScenicSpotMapper.class);
  private AiTravelPlanServiceImpl service;

  @BeforeAll
  static void initialize() {
    factory = Validation.buildDefaultValidatorFactory();
    TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "edited-draft"), ScenicSpot.class);
  }

  @AfterAll
  static void close() { factory.close(); }

  @BeforeEach
  void setUp() {
    service = new AiTravelPlanServiceImpl(candidates, factory.getValidator(), client, spots);
  }

  @AfterEach
  void noModelCalls() { verifyNoInteractions(candidates, client); }

  @Test
  void retainsEditedFieldsAndCustomActivities() {
    var result = service.prepareEditedDraft(request(null));
    assertEquals("修改后的计划", result.planName());
    assertEquals("北京", result.destination());
    assertEquals(LocalDate.of(2026, 11, 1), result.startDate());
    assertEquals(new BigDecimal("1234.50"), result.budget());
    assertEquals("计划说明", result.description());
    var day = result.days().getFirst();
    assertNull(day.id());
    assertEquals(result.startDate(), day.planDate());
    assertEquals("每天说明", day.description());
    var item = day.items().getFirst();
    assertNull(item.id());
    assertNull(item.scenicSpotId());
    assertNull(item.scenicSpotName());
    assertEquals("活动标题", item.title());
    assertEquals("活动备注", item.note());
    verifyNoInteractions(spots);
  }

  @Test
  void resolvesFreshSpotNamesWithoutOldCandidateRestriction() {
    ScenicSpot spot = new ScenicSpot();
    spot.setId(99L);
    spot.setName("最新名称");
    spot.setCity("北京市");
    spot.setStatus("ON_SALE");
    when(spots.selectList(any())).thenReturn(List.of(spot));
    var item = service.prepareEditedDraft(request(99L)).days().getFirst().items().getFirst();
    assertEquals(99L, item.scenicSpotId());
    assertEquals("最新名称", item.scenicSpotName());
    assertEquals("北京市", item.scenicSpotCity());
    verify(spots).selectList(argThat(wrapper -> {
      // 验证查询包含上架限制，模拟结果代表被数据库过滤后的记录。
      String sql = wrapper.getSqlSegment();
      return sql.contains("status") && sql.contains(" IN ")
        && ((com.baomidou.mybatisplus.core.conditions.AbstractWrapper<?, ?, ?>) wrapper)
          .getParamNameValuePairs().containsValue("ON_SALE");
    }));
    verifyNoMoreInteractions(spots);
  }

  @Test
  void rejectsMissingOrOffSaleSpot() {
    // ON_SALE 查询不会返回已下架或已删除的景点。
    when(spots.selectList(any())).thenReturn(List.of());
    assertBadRequest(request(99L));
  }

  @Test
  void rejectsMalformedNestedContentBeforeQuery() {
    var base = request(99L);
    for (List<PlanDayRequest> days : Arrays.asList(
      Arrays.asList((PlanDayRequest) null),
      List.of(new PlanDayRequest(1, null, "", null)),
      List.of(new PlanDayRequest(1, null, "", Arrays.asList((PlanItemRequest) null))),
      List.of(new PlanDayRequest(1, null, "", List.of(new PlanItemRequest("MORNING", 99L, "", "", 1)))),
      List.of(new PlanDayRequest(1, null, "", List.of(new PlanItemRequest("MORNING", 99L, "活动", "", 2))))
    )) {
      assertBadRequest(new AiDraftUpdateRequest(base.updatedAt(), base.planName(), base.destination(),
        base.startDate(), 1, base.budget(), base.description(), days));
    }
    verifyNoInteractions(spots);
  }

  @Test
  void rejectsMissingVersionOrInvalidBudgetBeforeQuery() {
    var base = request(null);
    assertBadRequest(null);
    assertBadRequest(new AiDraftUpdateRequest(null, base.planName(), base.destination(), null,
      1, base.budget(), "", base.days()));
    assertBadRequest(new AiDraftUpdateRequest(base.updatedAt(), base.planName(), base.destination(), null,
      1, new BigDecimal("-1"), "", base.days()));
    verifyNoInteractions(spots);
  }

  private void assertBadRequest(AiDraftUpdateRequest request) {
    var error = assertThrows(BusinessException.class, () -> service.prepareEditedDraft(request));
    assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
  }

  private AiDraftUpdateRequest request(Long spotId) {
    LocalDate date = LocalDate.of(2026, 11, 1);
    return new AiDraftUpdateRequest(Instant.parse("2026-10-21T01:00:00Z"),
      " 修改后的计划 ", " 北京 ", date, 1, new BigDecimal("1234.50"), " 计划说明 ",
      List.of(new PlanDayRequest(1, date, " 每天说明 ", List.of(
        new PlanItemRequest("MORNING", spotId, " 活动标题 ", " 活动备注 ", 1)))));
  }
}
