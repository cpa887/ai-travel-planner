package com.example.backend.exception;

import com.example.backend.controller.AuthController;
import com.example.backend.service.UserService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.stream.Stream;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RequestErrorHttpTest {

  static Stream<Arguments> invalidRequests() {
    return Stream.of(
      Arguments.of(
        post("/api/auth/login")
          .contentType(MediaType.APPLICATION_JSON)
          .content("""
            {"username":"","password":"test-password"}
            """),
        400,
        "用户名不能为空"
      ),
      Arguments.of(
        post("/api/auth/login")
          .contentType(MediaType.APPLICATION_JSON)
          .content("{"),
        400,
        "请求体格式错误或缺失，请检查请求内容"
      ),
      Arguments.of(
        post("/api/auth/login")
          .contentType(MediaType.TEXT_PLAIN)
          .content("invalid-body"),
        415,
        "请求内容类型不支持，请检查 Content-Type"
      ),
      Arguments.of(
        get("/api/auth/login"),
        405,
        "请求方法不支持"
      )
    );
  }

  @ParameterizedTest
  @MethodSource("invalidRequests")
  void invalidRequestUsesUnifiedErrorResponse(
    MockHttpServletRequestBuilder request,
    int expectedStatus,
    String expectedMessage
  ) throws Exception {
    UserService userService = mock(UserService.class);

    // 通过 Spring MVC 分派请求，不启动数据库或 MinIO。
    var mvc = MockMvcBuilders
      .standaloneSetup(new AuthController(userService))
      .setControllerAdvice(new GlobalExceptionHandler())
      .build();

    var result = mvc.perform(request)
      .andExpect(status().is(expectedStatus))
      .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
      .andExpect(jsonPath("$.code").value(expectedStatus))
      .andExpect(jsonPath("$.message").value(expectedMessage))
      // 错误响应保留 data 字段，值为 null。
      .andExpect(jsonPath("$").value(org.hamcrest.Matchers.hasKey("data")))
      .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));

    if (expectedStatus == 405) {
      result.andExpect(header().string("Allow", "POST"));
    }

    // 无效请求必须在进入登录业务前被拒绝。
    verifyNoInteractions(userService);
  }
}
