package com.example.backend.util;

/**
 * 通用文本清理，不包含具体业务校验。
 */
public final class TextNormalizer {

  private TextNormalizer () {
    // 工具类不需要创建实例。
  }

  /**
   * 去除首尾空格，如果为空则返回 null。
   */
  public static String trimToNull(String value) {
    return value == null || value.trim().isBlank() ? null : value.trim();
  }

  /**
   * 判断字符串是否包含非空白内容。
   */
  public static boolean hasEffectiveText(String value) {
    return value != null && !value.trim().isBlank();
  }
}
