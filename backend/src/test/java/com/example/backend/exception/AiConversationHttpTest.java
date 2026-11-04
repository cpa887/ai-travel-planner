package com.example.backend.exception;

import com.example.backend.config.SecurityConfig;
import com.example.backend.controller.AiConversationController;
import com.example.backend.service.AiConversationService;
import com.example.backend.service.AiConversationStreamService;
import com.example.backend.vo.AiStreamEventVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import jakarta.servlet.Filter;
import tools.jackson.databind.json.JsonMapper;
import java.time.Instant;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 加载真实安全过滤器和 MVC 校验，但不启动数据库、MinIO 或模型服务。 */
class AiConversationHttpTest {
  private AnnotationConfigWebApplicationContext context;
  private MockMvc mvc;
  private AiConversationService service;
  private AiConversationStreamService streamService;

  @Configuration
  @EnableWebMvc
  @Import({SecurityConfig.class, AiConversationController.class, GlobalExceptionHandler.class})
  static class TestConfig implements org.springframework.web.servlet.config.annotation.WebMvcConfigurer {
    @Bean AiConversationService aiTravelPlanService() { return mock(AiConversationService.class); }
    @Bean AiConversationStreamService aiConversationStreamService() {
      return mock(AiConversationStreamService.class);
    }
    @Bean JsonMapper jsonMapper() { return JsonMapper.builder().build(); }

    @Override
    public void addResourceHandlers(
      org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry registry
    ) {
      // 手动 MVC 测试上下文不会加载 Boot 默认资源映射，这里模拟其兜底行为。
      registry.addResourceHandler("/**").addResourceLocations("classpath:/static/");
    }
  }

  @BeforeEach
  void setUp() {
    context = new AnnotationConfigWebApplicationContext();
    context.setServletContext(new MockServletContext());
    context.getEnvironment().getPropertySources().addFirst(
      new org.springframework.core.env.MapPropertySource("test", java.util.Map.of(
        "app.jwt.secret", "test-only-signing-secret-at-least-32-characters-long")));
    context.register(TestConfig.class);
    context.refresh();
    service = context.getBean(AiConversationService.class);
    streamService = context.getBean(AiConversationStreamService.class);
    mvc = MockMvcBuilders.webAppContextSetup(context)
      .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
  }

  @AfterEach void close() { context.close(); }

  @Test
  void removedJsonMessageEndpointReturns404() throws Exception {
    // 使用合法普通用户身份验证路由已移除，避免被权限拦截掩盖结果。
    mvc.perform(post("/api/ai/conversations/94be966d-4223-4f9e-ba2e-92a85d24e199/messages")
        .header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content(body()))
      .andExpect(status().isNotFound())
      .andExpect(jsonPath("$.code").value(404));
    verifyNoInteractions(service, streamService);
  }

  @Test void oldFormEndpointIsRemoved() {
    // 直接检查 MVC 注册表，确保旧接口没有对应处理方法。
    var mapping = context.getBean(
      org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping.class);
    org.junit.jupiter.api.Assertions.assertTrue(
      mapping.getHandlerMethods().keySet().stream()
        .noneMatch(info -> info.getPatternValues().contains("/api/ai/travel-plans/generate")));
    verifyNoInteractions(service);
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "/api/ai/not-existing",
    "/api/ai/travel-plans/generate"
  })
  void missingEndpointReturns404(String path) throws Exception {
    // 使用普通用户 JWT 通过权限检查；第二个路径是已经删除的旧表单接口。
    var result = mvc.perform(post(path)
        .header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content("{}"))
      .andReturn();

    // 不存在的接口不得进入业务，更不能调用真实模型。
    verifyNoInteractions(service);
    var exception = result.getResolvedException();
    Assertions.assertEquals(404, result.getResponse().getStatus(),
      () -> "未匹配接口应返回 404，实际异常类型："
        + (exception == null ? "无" : exception.getClass().getName()));

    // 修复状态码后仍需满足项目统一错误结构，不能返回默认 HTML 或 ProblemDetail。
    content().contentTypeCompatibleWith("application/json").match(result);
    jsonPath("$.code").value(404).match(result);
    jsonPath("$.message").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.isEmptyOrNullString()))
      .match(result);
    jsonPath("$").value(org.hamcrest.Matchers.hasKey("data")).match(result);
    jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()).match(result);
  }

  private static final String DRAFT_PATH =
    "/api/ai/conversations/94be966d-4223-4f9e-ba2e-92a85d24e199/draft";

  @Test void draftUpdateRequiresLogin() throws Exception {
    mvc.perform(put(DRAFT_PATH).contentType("application/json").content(draftBody()))
      .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(401));
    verifyNoInteractions(service);
  }

  @Test void administratorCannotUpdateDraft() throws Exception {
    mvc.perform(put(DRAFT_PATH).header("Authorization", "Bearer " + token("ADMIN"))
        .contentType("application/json").content(draftBody()))
      .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(403));
    verifyNoInteractions(service);
  }

  @ParameterizedTest
  @ValueSource(strings = {"version", "days", "budget", "name"})
  void invalidDraftRequestReturns400(String invalidField) throws Exception {
    String body = switch (invalidField) {
      case "version" -> draftBody().replace("\"2026-10-21T01:00:00.123456789Z\"", "null");
      case "days" -> draftBody().replace("\"travelDays\":1", "\"travelDays\":8");
      case "budget" -> draftBody().replace("\"budget\":500", "\"budget\":-1");
      default -> draftBody().replace("\"planName\":\"计划\"", "\"planName\":\" \"");
    };
    mvc.perform(put(DRAFT_PATH).header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content(body))
      .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400));
    verifyNoInteractions(service);
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 404, 409})
  void draftBusinessErrorsPreserveStatus(int code) throws Exception {
    when(service.updateDraft(anyString(), anyString(), any())).thenThrow(
      new BusinessException(org.springframework.http.HttpStatus.valueOf(code), "请重新读取草稿"));
    mvc.perform(put(DRAFT_PATH).header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content(draftBody()))
      .andExpect(status().is(code)).andExpect(jsonPath("$.code").value(code))
      .andExpect(jsonPath("$.message").value("请重新读取草稿"));
  }

  @Test void draftSuccessReturnsNewVersionAndUsesAuthenticatedIdentity() throws Exception {
    var version = Instant.parse("2026-10-21T01:00:01.123456789Z");
    var draft = new com.example.backend.vo.AiTravelPlanDraftVO(
      "计划", "北京", null, 1, new java.math.BigDecimal("500"), "", java.util.List.of());
    when(service.updateDraft(anyString(), anyString(), any())).thenReturn(
      new com.example.backend.vo.AiConversationVO(
        "94be966d-4223-4f9e-ba2e-92a85d24e199", java.util.List.of(), null, draft, version));
    mvc.perform(put(DRAFT_PATH).header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content(draftBody()))
      .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
      .andExpect(jsonPath("$.data.draft.planName").value("计划"))
      .andExpect(jsonPath("$.data.updatedAt").value(version.toString()));
    // 纳秒版本必须完整传入服务，用户身份来自 JWT subject。
    verify(service).updateDraft(eq("1"), eq("94be966d-4223-4f9e-ba2e-92a85d24e199"),
      argThat(request -> request.updatedAt().equals(Instant.parse("2026-10-21T01:00:00.123456789Z"))));
  }

  @Test void draftDeletionRequiresLogin() throws Exception {
    mvc.perform(delete(DRAFT_PATH).contentType("application/json").content(deleteBody()))
      .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(401));
    verifyNoInteractions(service);
  }

  @Test void administratorCannotDeleteDraft() throws Exception {
    mvc.perform(delete(DRAFT_PATH).header("Authorization", "Bearer " + token("ADMIN"))
        .contentType("application/json").content(deleteBody()))
      .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(403));
    verifyNoInteractions(service);
  }

  @ParameterizedTest
  @ValueSource(strings = {"{}", "{\"updatedAt\":null}", "{\"updatedAt\":\"invalid\"}", ""})
  void draftDeletionRejectsInvalidVersion(String body) throws Exception {
    mvc.perform(delete(DRAFT_PATH).header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content(body))
      .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400));
    verifyNoInteractions(service);
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 404, 409})
  void draftDeletionPreservesBusinessStatus(int code) throws Exception {
    when(service.deleteDraft(anyString(), anyString(), any())).thenThrow(
      new BusinessException(org.springframework.http.HttpStatus.valueOf(code), "删除失败提示"));
    mvc.perform(delete(DRAFT_PATH).header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content(deleteBody()))
      .andExpect(status().is(code)).andExpect(jsonPath("$.code").value(code))
      .andExpect(jsonPath("$.message").value("删除失败提示"));
  }

  @Test void draftDeletionReturnsContextWithNoDraft() throws Exception {
    var version = Instant.parse("2026-10-21T01:00:01.123456789Z");
    var requirements = new com.example.backend.dto.AiTravelRequirements(
      "北京", 1, new java.math.BigDecimal("500"), 2, java.util.List.of("轻松"));
    var messages = java.util.List.of(new com.example.backend.dto.AiConversationMessage("user", "保留消息"));
    when(service.deleteDraft(anyString(), anyString(), any())).thenReturn(
      new com.example.backend.vo.AiConversationVO(
        "94be966d-4223-4f9e-ba2e-92a85d24e199", messages, requirements, null, version));
    mvc.perform(delete(DRAFT_PATH).header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content(deleteBody()))
      .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
      .andExpect(jsonPath("$.data.draft").value(org.hamcrest.Matchers.nullValue()))
      .andExpect(jsonPath("$.data.messages[0].content").value("保留消息"))
      .andExpect(jsonPath("$.data.requirements.destination").value("北京"))
      .andExpect(jsonPath("$.data.updatedAt").value(version.toString()));
    verify(service).deleteDraft("1", "94be966d-4223-4f9e-ba2e-92a85d24e199",
      Instant.parse("2026-10-21T01:00:00.123456789Z"));
    verifyNoMoreInteractions(service);
  }

  private static final String STREAM_PATH =
    "/api/ai/conversations/94be966d-4223-4f9e-ba2e-92a85d24e199/messages/stream";

  @Test
  void streamRequiresLogin() throws Exception {
    mvc.perform(post(STREAM_PATH).contentType("application/json").content(body())
        .accept("text/event-stream", "application/json"))
      .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(401))
      .andExpect(request().asyncNotStarted());
    verifyNoInteractions(service, streamService);
  }

  @Test
  void streamRejectsAdministrator() throws Exception {
    mvc.perform(post(STREAM_PATH).header("Authorization", "Bearer " + token("ADMIN"))
        .contentType("application/json").content(body()).accept("text/event-stream", "application/json"))
      .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(403))
      .andExpect(request().asyncNotStarted());
    verifyNoInteractions(service, streamService);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "{", "{}", "{\"content\":\" \"}"})
  void invalidStreamBodyReturnsJson400BeforeStarting(String body) throws Exception {
    // 同时接受 SSE 和 JSON：连接建立前的校验错误仍使用统一 JSON 响应。
    mvc.perform(post(STREAM_PATH).header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content(body).accept("text/event-stream", "application/json"))
      .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400))
      .andExpect(content().contentTypeCompatibleWith("application/json"))
      .andExpect(request().asyncNotStarted());
    verifyNoInteractions(service, streamService);
  }

  @Test
  void streamRejectsOversizedMessage() throws Exception {
    mvc.perform(post(STREAM_PATH).header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content("{\"content\":\"" + "x".repeat(2001) + "\"}")
        .accept("text/event-stream", "application/json"))
      .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400));
    verifyNoInteractions(service, streamService);
  }

  @Test
  void streamRejectsInvalidConversationId() throws Exception {
    mvc.perform(post("/api/ai/conversations/not-a-uuid/messages/stream")
        .header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content(body()).accept("text/event-stream", "application/json"))
      .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400));
    verifyNoInteractions(service, streamService);
  }

  @Test
  void streamRejectsUnsupportedMediaType() throws Exception {
    mvc.perform(post(STREAM_PATH).header("Authorization", "Bearer " + token("USER"))
        .contentType("text/plain").content("hello").accept("text/event-stream", "application/json"))
      .andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.code").value(415));
    verifyNoInteractions(service, streamService);
  }

  @Test
  void streamRejectsGetMethod() throws Exception {
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(STREAM_PATH)
        .header("Authorization", "Bearer " + token("USER"))
        .accept("text/event-stream", "application/json"))
      .andExpect(status().isMethodNotAllowed()).andExpect(jsonPath("$.code").value(405))
      .andExpect(header().string("Allow", "POST"));
    verifyNoInteractions(service, streamService);
  }

  @Test
  void streamUsesJwtIdentityAndCompletesAsyncWithSseFrames() throws Exception {
    var emitter = new SseEmitter(180_000L);
    when(streamService.stream(anyString(), anyString(), anyString())).thenReturn(emitter);
    var pending = mvc.perform(post(STREAM_PATH)
        .header("Authorization", "Bearer " + token("USER"))
        .contentType("application/json").content(body()).accept("text/event-stream", "application/json"))
      .andExpect(status().isOk()).andExpect(request().asyncStarted())
      .andExpect(content().contentTypeCompatibleWith("text/event-stream"))
      .andExpect(header().string("Cache-Control", "no-store, no-transform"))
      .andExpect(header().string("X-Accel-Buffering", "no"))
      .andReturn();

    String id = "94be966d-4223-4f9e-ba2e-92a85d24e199";
    var version = Instant.parse("2026-10-22T01:02:03.123456789Z");
    // 使用真实 emitter 和 MVC 序列化，确认事件分隔、中文和纳秒版本。
    emitter.send(SseEmitter.event().name("delta").data(
      new AiStreamEventVO(id, "你好😀", null, null, null), org.springframework.http.MediaType.APPLICATION_JSON));
    emitter.send(SseEmitter.event().name("complete").data(
      new AiStreamEventVO(id, null, version, true, null), org.springframework.http.MediaType.APPLICATION_JSON));
    emitter.complete();

    var finished = mvc.perform(
        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(pending))
      .andExpect(status().isOk())
      .andExpect(content().contentTypeCompatibleWith("text/event-stream"))
      .andReturn();
    String wire = finished.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    var frames = wire.split("\n\n");
    Assertions.assertEquals(2, frames.length);
    Assertions.assertTrue(frames[0].startsWith("event:delta\ndata:"));
    Assertions.assertTrue(frames[1].startsWith("event:complete\ndata:"));
    var mapper = context.getBean(JsonMapper.class);
    var delta = mapper.readTree(frames[0].substring(frames[0].indexOf("data:") + 5));
    var complete = mapper.readTree(frames[1].substring(frames[1].indexOf("data:") + 5));
    Assertions.assertEquals("你好😀", delta.get("message").asText());
    Assertions.assertEquals(version.toString(), complete.get("updatedAt").asText());
    Assertions.assertTrue(complete.get("hasDraft").asBoolean());
    Assertions.assertFalse(complete.has("data")); // SSE 不套用 Result。
    verify(streamService).stream("1", id, "去北京旅游");
    verifyNoMoreInteractions(streamService);
    verifyNoInteractions(service);
  }

  private String deleteBody() {
    return "{\"updatedAt\":\"2026-10-21T01:00:00.123456789Z\"}";
  }

  private String draftBody() {
    return """
      {"updatedAt":"2026-10-21T01:00:00.123456789Z","planName":"计划",
       "destination":"北京","startDate":null,"travelDays":1,"budget":500,
       "description":"","days":[{"dayNumber":1,"planDate":null,"description":"",
       "items":[{"timePeriod":"MORNING","scenicSpotId":null,"title":"休息","note":"","sortOrder":1}]}]}
      """;
  }

  private String token(String role) {
    var claims = JwtClaimsSet.builder().subject("1").issuedAt(Instant.now())
      .expiresAt(Instant.now().plusSeconds(120)).claim("role", role).build();
    var header = JwsHeader.with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build();
    return context.getBean(JwtEncoder.class).encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
  }

  private String body() {
    return "{\"content\":\"去北京旅游\"}";
  }
}
