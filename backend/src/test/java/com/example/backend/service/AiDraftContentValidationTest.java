package com.example.backend.service;

import com.example.backend.client.AiPlanClient;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.ScenicSpotMapper;
import com.example.backend.service.impl.AiTravelPlanServiceImpl;
import com.example.backend.vo.AiPlanClientVO;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 使用真实字段校验器；模型和数据库依赖均模拟。 */
class AiDraftContentValidationTest {
  private static ValidatorFactory factory;
  private final AiCandidateService candidates = mock(AiCandidateService.class);
  private final AiPlanClient client = mock(AiPlanClient.class);
  private final ScenicSpotMapper spots = mock(ScenicSpotMapper.class);
  private AiTravelPlanServiceImpl service;

  @BeforeAll
  static void openValidator() {
    factory = Validation.buildDefaultValidatorFactory();
  }

  @AfterAll
  static void closeValidator() {
    factory.close();
  }

  @BeforeEach
  void setUp() {
    service = new AiTravelPlanServiceImpl(candidates, factory.getValidator(), client, spots);
  }

  @AfterEach
  void noExternalCalls() {
    // 单纯校验内容不得查询候选、访问数据库或调用模型。
    verifyNoInteractions(candidates, client, spots);
  }

  @Test
  void acceptsCustomActivitiesAndMultipleItemsInSamePeriod() {
    assertDoesNotThrow(() -> service.validateDraftContent(
      draft(1, item("MORNING", 1), item("MORNING", 2), item("EVENING", 3)),
      1, HttpStatus.BAD_REQUEST));
  }

  @ParameterizedTest
  @MethodSource("invalidDrafts")
  void invalidContentReturns400ForUserAnd502ForModel(AiPlanClientVO draft) {
    for (HttpStatus status : List.of(HttpStatus.BAD_REQUEST, HttpStatus.BAD_GATEWAY)) {
      BusinessException error = assertThrows(BusinessException.class,
        () -> service.validateDraftContent(draft, 1, status));
      assertEquals(status, error.getStatusCode());
    }
  }

  static Stream<AiPlanClientVO> invalidDrafts() {
    return Stream.of(
      null,
      new AiPlanClientVO("", "", List.of(new AiPlanClientVO.Day(1, "", List.of(item("MORNING", 1))))),
      new AiPlanClientVO("计划", "", null),
      new AiPlanClientVO("计划", "", Arrays.asList((AiPlanClientVO.Day) null)),
      draft(1, (AiPlanClientVO.Item) null),
      draft(1),
      draft(2, item("MORNING", 1)),
      draft(1, item("MORNING", 2)),
      draft(1, item("MORNING", 1), item("NOON", 1)),
      draft(1, item("EVENING", 1), item("MORNING", 2)),
      draft(1, item("UNKNOWN", 1)),
      draft(1, new AiPlanClientVO.Item("MORNING", -1L, "活动", "", 1)),
      draft(1, new AiPlanClientVO.Item("MORNING", null, "活动", "x".repeat(1001), 1))
    );
  }

  @Test
  void rejectsMissingOutOfRangeOrMismatchedDayCount() {
    for (Integer count : Arrays.asList(null, 0, 8, 2)) {
      BusinessException error = assertThrows(BusinessException.class,
        () -> service.validateDraftContent(draft(1, item("MORNING", 1)), count, HttpStatus.BAD_REQUEST));
      assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }
  }

  private static AiPlanClientVO draft(int day, AiPlanClientVO.Item... items) {
    return new AiPlanClientVO("计划", "",
      List.of(new AiPlanClientVO.Day(day, "", Arrays.asList(items))));
  }

  private static AiPlanClientVO.Item item(String period, int order) {
    return new AiPlanClientVO.Item(period, null, "自由活动", "", order);
  }
}
