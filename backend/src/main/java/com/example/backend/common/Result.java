package com.example.backend.common;

/**
 * 普通 JSON 接口的统一响应外层。
 * @param code 成功为 0，失败使用对应的 HTTP 状态码
 * @param message 操作结果或错误提示
 * @param data 业务数据，无数据时为 null
 */
public record Result<T>(
  int code,
  String message,
  T data
) {

  /**
   * 返回业务数据，包括查询成功但数据为 null 的情况。
   */
  public static <T> Result<T> success(T data) {
    return new Result<>(0, "操作成功", data);
  }

  /**
   * 操作成功，无业务数据。
   * 仅用于需要响应正文的接口，204 不使用此方法。
   */
  public static Result<Void> success() {
    return new Result<>(0, "操作成功", null);
  }

  /**
   * 构造错误正文。
   * HTTP 状态由异常处理器或 Security 同步设置。
   */
  public static Result<Void> failure(int code, String message) {
    return new Result<>(code, message, null);
  }
}
