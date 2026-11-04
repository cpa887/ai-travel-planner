package com.example.backend.common;

import com.example.backend.exception.BusinessException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PaginationSupportTest {

  @ParameterizedTest
  @CsvSource({
    "1, 1",
    "1, 100",
    "2, 6",
    "3, 10"
  })
  void acceptsValidPagination(long page, long pageSize) {
    // 最小值、最大值和普通分页参数都应允许通过。
    assertDoesNotThrow(() -> PaginationSupport.validate(page, pageSize));
  }

  @ParameterizedTest
  @CsvSource({
    "0, 10",
    "-1, 10",
    "0, 101"
  })
  void rejectsInvalidPage(long page, long pageSize) {
    // 两个参数都非法时，仍然优先报告页码错误。
    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> PaginationSupport.validate(page, pageSize)
    );

    // 分别校验 HTTP 状态和业务提示。
    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    assertEquals("page 必须大于等于 1", exception.getReason());
  }

  @ParameterizedTest
  @CsvSource({
    "1, 0",
    "1, -1",
    "1, 101"
  })
  void rejectsInvalidPageSize(long page, long pageSize) {
    BusinessException exception = assertThrows(
      BusinessException.class,
      () -> PaginationSupport.validate(page, pageSize)
    );

    // 分页大小越界属于请求参数错误。
    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    assertEquals("pageSize 必须在 1 到 100 之间", exception.getReason());
  }
}
