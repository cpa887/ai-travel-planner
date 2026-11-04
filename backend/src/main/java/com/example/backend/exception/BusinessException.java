package com.example.backend.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * 统一业务异常，供用户、景点等模块使用。
 */
public class BusinessException extends ResponseStatusException {

  public BusinessException(HttpStatus status, String message) {
    // 保留状态码和业务提示，复用现有的全局异常处理。
    super(status, message);
  }
}
