package com.example.backend.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

  @Test
  void preservesNotFoundStatusAndMessage() {
    GlobalExceptionHandler handler = new GlobalExceptionHandler();

    // 模拟 Service 抛出的“景点不存在”异常。
    ResponseStatusException exception = new ResponseStatusException(
      HttpStatus.NOT_FOUND,
      "景点不存在或已下架"
    );

    var response = handler.handleResponseStatus(exception);

    // HTTP 状态与响应体中的状态必须一致。
    assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    var body = response.getBody();
    assertNotNull(body);
    assertEquals(404, body.code());
    assertEquals("景点不存在或已下架", body.message());
    assertNull(body.data());
  }

  @Test
  void preservesConflictStatusAndMessage() {
    GlobalExceptionHandler handler = new GlobalExceptionHandler();

    // 模拟删除仍被景点使用的分类，不需要实际操作数据库。
    ResponseStatusException exception = new ResponseStatusException(
      HttpStatus.CONFLICT,
      "该分类仍被景点使用，不能删除"
    );

    var response = handler.handleResponseStatus(exception);

    // 数据冲突应返回 409，不能被转换为服务器错误 500。
    assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    var body = response.getBody();
    assertNotNull(body);
    assertEquals(409, body.code());
    assertEquals("该分类仍被景点使用，不能删除", body.message());
    assertNull(body.data());
  }
}
