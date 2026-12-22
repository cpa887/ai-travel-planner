package com.example.backend.common;

import org.springframework.http.HttpStatus;

import com.example.backend.exception.BusinessException;

/**
 * 分页公共规则。
 * 集中管理默认值和参数校验，不包含具体业务查询。
 */
public final class PaginationSupport {
  // 注解的 defaultValue 需要字符串，因此这里使用字符串常量。
  public static final String DEFAULT_PAGE = "1"; // 默认页码
  public static final String PUBLIC_PAGE_SIZE = "10"; // 默认分页大小
  public static final String ADMIN_PAGE_SIZE = "10"; // 管理员分页大小
  public static final long MAX_PAGE_SIZE = 100L; // 最大分页大小

  private PaginationSupport() {
    // 工具类不需要创建实例。
  }

  /**
   * 校验分页参数。
   * 保留原有异常类型、校验顺序和错误消息。
   */
  public static void validate(long page, long pageSize) {
    if (page < 1) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "page 必须大于等于 1");
    }

    if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "pageSize 必须在 1 到 " + MAX_PAGE_SIZE + " 之间");
    }
  }
}
