package com.example.backend.client;

import com.example.backend.dto.AiPlanClientRequest;
import com.example.backend.exception.BusinessException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.http.*;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiPlanClientTest {
  private ValidatorFactory factory;
  private AiPlanClient client;
  private HttpClient transport;

  @BeforeEach
  void setUp() {
    factory = Validation.buildDefaultValidatorFactory();
    client = new AiPlanClient(JsonMapper.builder().build(), factory.getValidator(),
      "http://unused.invalid/", "test-only-key", "1s", "1s");
    // 关闭构造器创建的客户端，再替换传输层；测试不发送网络请求。
    client.shutdown();
    transport = mock(HttpClient.class);
    ReflectionTestUtils.setField(client, "httpClient", transport);
  }

  @AfterEach
  void tearDown() {
    client.shutdown();
    factory.close();
  }

  @ParameterizedTest
  @CsvSource({"429,429", "504,504", "401,503", "403,503", "503,503", "500,502"})
  void preservesSafeStatusWithoutLeakingResponse(int upstream, int expected) throws Exception {
    respond(upstream, "private-provider-detail test-only-key");
    var error = assertThrows(BusinessException.class, () -> client.generate(request()));
    assertEquals(expected, error.getStatusCode().value());
    assertFalse(error.getReason().contains("private-provider-detail"));
    assertFalse(error.getReason().contains("test-only-key"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"{", "null", "{}", "{\"planName\":\"test\",\"description\":\"\",\"days\":[]}"})
  void rejectsMalformedOrInvalidDraft(String body) throws Exception {
    respond(200, body);
    var error = assertThrows(BusinessException.class, () -> client.generate(request()));
    assertEquals(502, error.getStatusCode().value());
  }

  @Test
  void mapsTransportTimeout() throws Exception {
    when(transport.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
      .thenThrow(new HttpTimeoutException("private transport detail"));
    var error = assertThrows(BusinessException.class, () -> client.generate(request()));
    assertEquals(504, error.getStatusCode().value());
    assertEquals("AI 生成超时，请稍后重试", error.getReason());
  }

  @Test
  void acceptsValidatedDraftAndBuildsInternalPath() throws Exception {
    respond(200, """
      {"planName":"一日游","description":"","days":[{"dayNumber":1,"description":"",
      "items":[{"timePeriod":"MORNING","scenicSpotId":null,"title":"休息","note":"","sortOrder":1}]}]}
      """);
    assertEquals("一日游", client.generate(request()).planName());
    var capture = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
    verify(transport).send(capture.capture(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
    assertEquals("/internal/travel-plans/generate", capture.getValue().uri().getPath());
    assertEquals("test-only-key", capture.getValue().headers().firstValue("X-Internal-Key").orElseThrow());
  }

  @SuppressWarnings("unchecked")
  private void respond(int status, String body) throws Exception {
    HttpResponse<String> response = mock(HttpResponse.class);
    when(response.statusCode()).thenReturn(status);
    // 错误状态不会读取正文，因此使用 lenient 避免无意义的桩校验。
    lenient().when(response.body()).thenReturn(body);
    when(transport.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
      .thenReturn(response);
  }

  private AiPlanClientRequest request() {
    return new AiPlanClientRequest("北京", 1, new BigDecimal("500"), 2,
      List.of("轻松"), "", List.of(), null);
  }
}
