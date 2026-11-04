package com.example.backend.service;

import com.example.backend.client.AiPlanClient;
import com.example.backend.dto.AiPlanClientRequest;
import com.example.backend.dto.AiTravelRequirements;
import com.example.backend.entity.ScenicSpot;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.ScenicSpotMapper;
import com.example.backend.service.impl.AiTravelPlanServiceImpl;
import com.example.backend.vo.AiPlanClientVO;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiTravelPlanServiceTest {

  @org.junit.jupiter.api.BeforeAll
  static void initializeMapperMetadata() {
    // 独立单元测试不启动 MyBatis，显式初始化 Lambda 查询所需的表信息。
    var assistant = new org.apache.ibatis.builder.MapperBuilderAssistant(
      new com.baomidou.mybatisplus.core.MybatisConfiguration(), "ai-test");
    com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, ScenicSpot.class);
  }

  @Mock private AiCandidateService aiCandidateService;
  @Mock private Validator validator;
  @Mock private AiPlanClient aiPlanClient;
  @Mock private ScenicSpotMapper scenicSpotMapper;

  @InjectMocks
  private AiTravelPlanServiceImpl service;

  @Test
  void rejectsSpotOutsideCandidates() {
    var request = request();

    // 本次候选集合只有景点1。
    var candidate = new AiPlanClientRequest.CandidateSpot(
      1L, "测试景点", "杭州", "自然风光",
      List.of("轻松"), null, 120
    );
    when(aiCandidateService.listCandidates("杭州"))
      .thenReturn(List.of(candidate));

    // 模拟 Python 返回景点999，不发送真实 HTTP 请求。
    var item = new AiPlanClientVO.Item(
      "MORNING", 999L, "游览景点", "", 1
    );
    var draft = new AiPlanClientVO(
      "杭州一日游", "",
      List.of(new AiPlanClientVO.Day(1, "", List.of(item)))
    );
    when(aiPlanClient.generate(any())).thenReturn(draft);

    // 本用例聚焦候选集合校验，字段注解校验模拟为通过。
    when(validator.validate(request)).thenReturn(Set.of());
    when(validator.validate(draft)).thenReturn(Set.of());

    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> service.generateForConversation(request, "请生成行程", null)
    );

    assertEquals(HttpStatus.BAD_GATEWAY, exception.getStatusCode());
    assertEquals(
      "AI 使用了候选范围以外的景点，请重新生成",
      exception.getReason()
    );

    // 应在候选集合校验阶段拒绝，不继续查库回显景点。
    verifyNoInteractions(scenicSpotMapper);
  }

  @Test
  void rejectsSpotUnavailableAfterGeneration() {
    var request = prepareCandidates();
    when(aiPlanClient.generate(any())).thenReturn(draftWithSpot(1L));
    // 模拟生成后重新查询上架景点，原候选已下架或被删除。
    when(scenicSpotMapper.selectList(any())).thenReturn(List.of());

    BusinessException exception = assertThrows(
      BusinessException.class, () -> service.generateForConversation(request, "请生成行程", null)
    );

    assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    assertEquals("部分景点已下架或不存在，请重新生成行程", exception.getReason());
    var order = inOrder(aiPlanClient, scenicSpotMapper);
    order.verify(aiPlanClient).generate(any());
    order.verify(scenicSpotMapper).selectList(any());
    verifyNoMoreInteractions(scenicSpotMapper);
  }

  @Test
  void returnsEditableDraftWithFreshScenicSpotInformation() {
    var request = prepareCandidates();
    when(aiPlanClient.generate(any())).thenReturn(draftWithSpot(1L));

    ScenicSpot currentSpot = new ScenicSpot();
    currentSpot.setId(1L);
    currentSpot.setName("数据库最新景点名称");
    currentSpot.setCity("杭州");
    currentSpot.setStatus("ON_SALE");
    when(scenicSpotMapper.selectList(any())).thenReturn(List.of(currentSpot));

    var result = service.generateForConversation(request, "请生成行程", null);

    assertEquals("杭州", result.destination());
    assertEquals(request.budget(), result.budget());
    assertEquals(request.travelDays(), result.travelDays());
    assertNull(result.startDate());
    var day = result.days().getFirst();
    assertNull(day.id());
    assertNull(day.planDate());
    var item = day.items().getFirst();
    assertNull(item.id());
    assertEquals(1L, item.scenicSpotId());
    assertEquals("数据库最新景点名称", item.scenicSpotName());
    assertEquals("杭州", item.scenicSpotCity());
    // 只允许查询，不应更新景点或增加浏览量。
    verify(scenicSpotMapper).selectList(any());
    verifyNoMoreInteractions(scenicSpotMapper);
  }

  @Test
  void allowsCustomActivityWithoutScenicSpot() {
    var request = prepareCandidates();
    when(aiPlanClient.generate(any())).thenReturn(draftWithSpot(null));

    var result = service.generateForConversation(request, "请生成行程", null);

    var item = result.days().getFirst().items().getFirst();
    assertNull(item.scenicSpotId());
    assertNull(item.scenicSpotName());
    assertNull(item.scenicSpotCity());
    assertEquals("自由活动", item.title());
    verifyNoInteractions(scenicSpotMapper);
  }

  @Test
  void stopsBeforeModelCallWhenNoCandidatesMatch() {
    var request = request();
    when(aiCandidateService.listCandidates("杭州"))
      .thenThrow(new BusinessException(
        HttpStatus.BAD_REQUEST,
        "当前目的地没有可用的已上架景点，请调整目的地"
      ));

    BusinessException exception = assertThrows(
      BusinessException.class, () -> service.generateForConversation(request, "请生成行程", null)
    );

    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    verifyNoInteractions(aiPlanClient, scenicSpotMapper);
  }

  /** 测试数据均在内存中构造，Mapper 和模型客户端均为模拟对象。 */
  private AiTravelRequirements prepareCandidates() {
    var candidate = new AiPlanClientRequest.CandidateSpot(
      1L, "候选快照名称", "杭州", "自然风光",
      List.of("轻松"), null, 120
    );
    when(aiCandidateService.listCandidates("杭州"))
      .thenReturn(List.of(candidate));
    // 本组测试聚焦业务流程；Mockito 的 Validator 默认返回空校验结果集合。
    return request();
  }

  private AiTravelRequirements request() {
    return new AiTravelRequirements(
      "杭州", 1, new BigDecimal("500"), 1, List.of("自然风光")
    );
  }

  private AiPlanClientVO draftWithSpot(Long scenicSpotId) {
    var item = new AiPlanClientVO.Item(
      "MORNING", scenicSpotId,
      scenicSpotId == null ? "自由活动" : "游览景点", "", 1
    );
    return new AiPlanClientVO(
      "杭州一日游", "",
      List.of(new AiPlanClientVO.Day(1, "", List.of(item)))
    );
  }
}
