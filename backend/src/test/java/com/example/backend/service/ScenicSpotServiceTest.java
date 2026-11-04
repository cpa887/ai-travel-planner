package com.example.backend.service;

import com.example.backend.service.impl.ScenicSpotServiceImpl;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.provider.ValueSource;

import com.example.backend.dto.ScenicSpotRequest;
import com.example.backend.entity.ScenicSpot;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.ScenicSpotMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScenicSpotServiceTest {

  @Mock
  private ScenicSpotMapper scenicSpotMapper;

  @Mock
  private ScenicSpotQueryService scenicSpotQueryService;

  @Mock
  private ScenicSpotClassificationService classificationService;

  @InjectMocks
  private ScenicSpotServiceImpl scenicSpotService;

  @BeforeEach
  void mockPageResult() {
    // 与真实 selectPage 一致，返回传入的分页对象；非列表测试无需调用它。
    lenient().when(scenicSpotMapper.selectPage(any(), any()))
      .thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  void unavailableScenicSpotReturnsNotFound() {
    // 模拟更新条件未命中：景点不存在或不是上架状态。
    when(scenicSpotMapper.incrementViewCountIfOnSale(1L))
      .thenReturn(0);

    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> scenicSpotService.getPublicDetail(1L)
    );

    assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    assertEquals("景点不存在或已下架", exception.getReason());

    // 无法递增时立即拒绝，不再查询详情、分类或标签。
    verify(scenicSpotMapper).incrementViewCountIfOnSale(1L);
    verifyNoMoreInteractions(scenicSpotMapper);
    verifyNoInteractions(scenicSpotQueryService, classificationService);
  }

  @Test
  void publicDetailReturnsUpdatedViewCountWithoutWritingWholeEntity() {
    ScenicSpot updatedSpot = new ScenicSpot();
    updatedSpot.setId(1L);
    updatedSpot.setStatus("ON_SALE");
    updatedSpot.setViewCount(11L);

    // 模拟原子递增成功，随后查询得到更新后的记录。
    when(scenicSpotMapper.incrementViewCountIfOnSale(1L)).thenReturn(1);
    when(scenicSpotQueryService.findOnSaleByIdOrThrow(1L))
      .thenReturn(updatedSpot);
    when(classificationService.getCategory(1L)).thenReturn(null);
    when(classificationService.getTags(1L)).thenReturn(List.of());

    ScenicSpot result = scenicSpotService.getPublicDetail(1L);

    assertEquals(Long.valueOf(11L), result.getViewCount());
    assertEquals("ON_SALE", result.getStatus());
    assertNull(result.getCategory());
    assertEquals(List.of(), result.getTags());

    // 先递增，再读取；不能在 Java 中再次加一。
    var order = inOrder(scenicSpotMapper, scenicSpotQueryService);
    order.verify(scenicSpotMapper).incrementViewCountIfOnSale(1L);
    order.verify(scenicSpotQueryService).findOnSaleByIdOrThrow(1L);

    verify(classificationService).getCategory(1L);
    verify(classificationService).getTags(1L);

    // Mapper 只应执行原子递增，不能再写回整个景点实体。
    verifyNoMoreInteractions(scenicSpotMapper);
  }

  @ParameterizedTest
  @CsvSource({
    "ON_SALE, OFF_SALE",
    "OFF_SALE, ON_SALE"
  })
  void statusChangeOnlyWritesStatus(String oldStatus, String newStatus) {
    ScenicSpot existing = new ScenicSpot();
    existing.setId(1L);
    existing.setStatus(oldStatus);
    existing.setName("原景点名称");
    existing.setViewCount(10L);

    // 模拟更新后重新查到的数据，浏览量可能已被其他请求增加。
    ScenicSpot refreshed = new ScenicSpot();
    refreshed.setId(1L);
    refreshed.setStatus(newStatus);
    refreshed.setName("原景点名称");
    refreshed.setViewCount(11L);

    when(scenicSpotQueryService.findByIdOrThrow(1L))
      .thenReturn(existing, refreshed);
    when(scenicSpotMapper.updateById(any(ScenicSpot.class))).thenReturn(1);

    ScenicSpot result = "ON_SALE".equals(newStatus)
      ? scenicSpotService.putOnline(1L)
      : scenicSpotService.takeOffline(1L);

    // 捕获实际交给 Mapper 的对象，检查更新范围。
    ArgumentCaptor<ScenicSpot> captor =
      ArgumentCaptor.forClass(ScenicSpot.class);
    verify(scenicSpotMapper).updateById(captor.capture());

    ScenicSpot update = captor.getValue();
    assertEquals(Long.valueOf(1L), update.getId());
    assertEquals(newStatus, update.getStatus());
    assertNull(update.getViewCount(), "不能写回旧浏览量");
    assertNull(update.getName(), "不能写回旧名称");
    assertNull(update.getDescription(), "不能写回旧简介");

    // 返回重新查询的完整对象，而不是只包含 ID 和状态的更新对象。
    assertSame(refreshed, result);
    verify(scenicSpotQueryService, times(2)).findByIdOrThrow(1L);
  }

  @Test
  void editingOfflineSpotDoesNotOverwriteStatusOrViewCount() {
    ScenicSpot existing = new ScenicSpot();
    existing.setId(1L);
    existing.setStatus("OFF_SALE");
    existing.setViewCount(10L);

    // 模拟编辑期间其他请求已上架景点，并增加了浏览量。
    ScenicSpot refreshed = new ScenicSpot();
    refreshed.setId(1L);
    refreshed.setName("新名称");
    refreshed.setStatus("ON_SALE");
    refreshed.setViewCount(11L);

    when(scenicSpotQueryService.findByIdOrThrow(1L))
      .thenReturn(existing, refreshed);
    when(scenicSpotMapper.updateById(any(ScenicSpot.class))).thenReturn(1);

    ScenicSpotRequest request = new ScenicSpotRequest(
      "新名称", "杭州", "新简介", "详细描述",
      "景点地址", "09:00-17:00", 60, null
    );

    ScenicSpot result = scenicSpotService.update(1L, request);

    ArgumentCaptor<ScenicSpot> captor =
      ArgumentCaptor.forClass(ScenicSpot.class);
    verify(scenicSpotMapper).updateById(captor.capture());

    ScenicSpot update = captor.getValue();
    assertEquals(Long.valueOf(1L), update.getId());
    assertEquals("新名称", update.getName());
    assertEquals("新简介", update.getDescription());
    assertNull(update.getStatus(), "编辑不能写回旧上下架状态");
    assertNull(update.getViewCount(), "编辑不能写回旧浏览量");

    // 编辑只要求景点存在，不能要求它已经上架。
    verify(scenicSpotQueryService, never()).findOnSaleByIdOrThrow(anyLong());
    verify(scenicSpotQueryService, times(2)).findByIdOrThrow(1L);
    assertSame(refreshed, result);
  }

  @BeforeAll
  static void initializeQueryMetadata() {
    // 单元测试不启动数据库，只初始化 Lambda 查询需要的字段映射。
    TableInfoHelper.initTableInfo(
      new MapperBuilderAssistant(new MybatisConfiguration(), "scenic-test"),
      ScenicSpot.class
    );
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void searchKeepsCityAndRoleRestrictions(boolean publicQuery) {
    if (publicQuery) {
      scenicSpotService.listPublic(1, 10, " 杭州 ", " 西湖 ", null, null);
    } else {
      scenicSpotService.listForAdmin(1, 10, " 杭州 ", " 西湖 ");
    }

    ArgumentCaptor<LambdaQueryWrapper<ScenicSpot>> captor =
      ArgumentCaptor.captor();
    verify(scenicSpotMapper).selectPage(any(), captor.capture());
    var query = captor.getValue();
    String sql = query.getSqlSegment();

    // 关键词的 OR 条件必须被括号包住，不能绕过城市和上架限制。
    assertTrue(sql.contains("AND (name LIKE"), sql);
    assertTrue(sql.contains("OR city LIKE"), sql);
    assertTrue(sql.contains("OR description LIKE"), sql);
    assertTrue(sql.contains("city IN"), sql);
    assertTrue(sql.contains("ORDER BY id ASC"), sql);
    assertEquals(publicQuery, sql.contains("status ="), sql);
    var values = query.getParamNameValuePairs().values();
    assertTrue(values.contains("杭州"));
    assertTrue(values.contains("杭州市"));
    assertEquals(3L, values.stream().filter("%西湖%"::equals).count());
    assertEquals(publicQuery, values.contains("ON_SALE"));
  }

  @Test
  void creationKeepsEditableFieldsAndInitialState() {
    var request = new ScenicSpotRequest(
      " 西湖 ", " 杭州 ", "简介", "详情", "地址",
      "全天", 120, "https://example.test/cover.jpg"
    );
    ScenicSpot created = scenicSpotService.create(request);
    verify(scenicSpotMapper).insert(created);
    assertEquals("西湖", created.getName());
    assertEquals("杭州", created.getCity());
    assertEquals("简介", created.getDescription());
    assertEquals("详情", created.getDetail());
    assertEquals("地址", created.getAddress());
    assertEquals("全天", created.getOpeningHours());
    assertEquals(120, created.getSuggestedMinutes());
    assertEquals(request.coverImageUrl(), created.getCoverImageUrl());
    // 共用字段复制不能丢失新增时的默认状态。
    assertEquals("ON_SALE", created.getStatus());
    assertEquals(0L, created.getViewCount());
  }

  @ParameterizedTest
  @CsvSource({"true, 北京", "true, 北京市", "false, 北京", "false, 北京市"})
  void cityAliasesUseExactMatchingForBothLists(boolean publicQuery, String city) {
    if (publicQuery) {
      scenicSpotService.listPublic(1, 10, " " + city + " ", null, null, null);
    } else {
      scenicSpotService.listForAdmin(1, 10, " " + city + " ", null);
    }
    ArgumentCaptor<LambdaQueryWrapper<ScenicSpot>> captor = ArgumentCaptor.captor();
    verify(scenicSpotMapper).selectPage(any(), captor.capture());
    var query = captor.getValue();
    String sql = query.getSqlSegment();
    // 城市使用别名精确匹配，不扩大为任意地址的模糊匹配。
    assertTrue(sql.contains("city IN"), sql);
    assertFalse(sql.contains("LIKE"), sql);
    var values = query.getParamNameValuePairs().values();
    assertTrue(values.containsAll(List.of("北京", "北京市")));
    assertEquals(publicQuery ? 3 : 2, values.size());
    assertEquals(publicQuery, values.contains("ON_SALE"));
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void blankCityKeepsListUnfiltered(boolean publicQuery) {
    if (publicQuery) {
      scenicSpotService.listPublic(1, 10, "   ", null, null, null);
    } else {
      scenicSpotService.listForAdmin(1, 10, "   ", null);
    }
    ArgumentCaptor<LambdaQueryWrapper<ScenicSpot>> captor = ArgumentCaptor.captor();
    verify(scenicSpotMapper).selectPage(any(), captor.capture());
    String sql = captor.getValue().getSqlSegment();
    // 列表重置筛选仍查询所有城市，不能沿用 AI 缺少目的地时的空结果规则。
    assertFalse(sql.contains("city"), sql);
    assertFalse(sql.contains("1 = 0"), sql);
    assertEquals(publicQuery, sql.contains("status ="), sql);
  }
}
