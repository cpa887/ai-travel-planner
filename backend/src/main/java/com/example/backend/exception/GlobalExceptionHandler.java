package com.example.backend.exception;

import com.example.backend.common.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;


/**
 * 统一处理业务异常，避免接口直接返回默认的 HTML 错误页面。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

  /**
   * 处理请求参数和业务规则错误。
   */
  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Result<Void>> handleIllegalArgument(IllegalArgumentException exception) {
    return ResponseEntity
      .badRequest()
      .body(Result.failure(
        400,
        exception.getMessage()
      ));
  }

  /**
   * 处理数据库约束冲突。
   */
  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<Result<Void>> handleDataIntegrity(DataIntegrityViolationException exception) {
    return ResponseEntity
      .status(HttpStatus.CONFLICT)
      .body(Result.failure(
        409,
        "数据冲突，请检查请求内容"
      ));
  }

  /**
   * 处理未预期的服务端异常。
   */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<Result<Void>> handleException(Exception exception) {
    // 异常堆栈仅记录在服务端，响应中不返回内部细节。
    log.error("接口发生未预期异常", exception);

    return ResponseEntity
      .status(HttpStatus.INTERNAL_SERVER_ERROR)
      .body(Result.failure(
        500,
        "服务器错误，请稍后再试"
      ));
  }

  /**
   * 保留业务异常指定的状态码和提示。
   */
  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Result<Void>> handleResponseStatus(ResponseStatusException exception) {
    // getReason() 只取业务提示，不使用包含额外异常信息的 getMessage()。
    String message = exception.getReason();
    if (message == null || message.isBlank()) {
      message = "请求处理失败";
    }

    return ResponseEntity
      .status(exception.getStatusCode())
      .body(Result.failure(
        exception.getStatusCode().value(),
        message
      ));
  }

  /**
   * 处理 @Valid 请求 DTO 校验失败。
   */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<Result<Void>> handleValidation(MethodArgumentNotValidException exception) {
    // 只返回校验注解中的提示，不返回被拒绝的值，避免泄露密码等输入。
    String message = exception.getBindingResult()
      .getAllErrors()
      .stream()
      .map(error -> error.getDefaultMessage())
      .filter(text -> text != null && !text.isBlank())
      .findFirst()
      .orElse("请求参数校验失败");

    return ResponseEntity
      .badRequest()
      .body(Result.failure(
        400,
        message
      ));
  }

  /**
   * 处理 JSON 格式错误、字段类型不匹配或必需请求体缺失。
   */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<Result<Void>> handleUnreadableBody(HttpMessageNotReadableException exception) {
    // 不返回底层解析异常，避免暴露请求内容和内部类型信息。
    return ResponseEntity
      .badRequest()
      .body(Result.failure(
        400,
        "请求体格式错误或缺失，请检查请求内容"
      ));
  }

  /**
   * 处理路径参数或查询参数的类型错误，例如景点 ID 不是数字。
   */
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<Result<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
    String message = "参数 " + exception.getName() + " 格式不正确";    // 只说明哪个参数有误，不回显用户输入或底层 Java 类型。

    return ResponseEntity
      .badRequest()
      .body(Result.failure(
        400,
        message
      ));
  }

  /**
   * 处理 multipart 请求缺少必需部分，例如上传头像时漏传 file。
   */
  @ExceptionHandler(MissingServletRequestPartException.class)
  public ResponseEntity<Result<Void>> handleMissingRequestPart(MissingServletRequestPartException exception) {
    // 只返回缺失部分的名称，不暴露文件内容或内部异常信息。
    String message = "缺少上传请求字段：" + exception.getRequestPartName();

    return ResponseEntity
      .badRequest()
      .body(Result.failure(
        400,
        message
      ));
  }

  /**
   * 处理上传文件或整个 multipart 请求超过服务器限制。
   */
  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<Result<Void>> handleUploadSizeExceeded(MaxUploadSizeExceededException exception) {
    // 文件大小和请求总大小可能有不同限制，不在这里写死具体数值。
    return ResponseEntity
      .status(HttpStatus.CONTENT_TOO_LARGE)
      .body(Result.failure(
        413,
        "上传内容超过服务器大小限制"
      ));
  }

  /**
   * 处理接口不支持的请求内容类型。
   */
  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  public ResponseEntity<Result<Void>> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException exception) {
    return ResponseEntity
      .status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
      // 保留框架提供的支持类型等响应头。
      .headers(exception.getHeaders())
      .body(Result.failure(
        415,
        "请求内容类型不支持，请检查 Content-Type"
      ));
  }

  /**
   * 处理接口不支持的 HTTP 请求方法。
   */
  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<Result<Void>> handleUnsupportedMethod(HttpRequestMethodNotSupportedException exception) {
    return ResponseEntity
      .status(HttpStatus.METHOD_NOT_ALLOWED)
      // 保留 Allow 响应头，说明接口支持哪些请求方法。
      .headers(exception.getHeaders())
      .body(Result.failure(
        405,
        "请求方法不支持"
      ));
  }

  /**
   * 处理未匹配的接口或不存在的静态资源。
   */
  @ExceptionHandler({
    NoHandlerFoundException.class,
    NoResourceFoundException.class
  })
  public ResponseEntity<Result<Void>> handleNotFound(Exception exception) {
    // 返回固定提示，不暴露资源路径或框架内部异常信息。
    return ResponseEntity
      .status(HttpStatus.NOT_FOUND)
      .body(Result.failure(
        404,
        "请求的接口或资源不存在"
      ));
  }
}
