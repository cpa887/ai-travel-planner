package com.example.backend.util;

import java.util.List;

/**
 * 兼容城市名带“市”和不带“市”的常见写法。
 */
public final class CityNameNormalizer {

  private CityNameNormalizer() {
    // 工具类不需要创建实例。
  }

  public static List<String> aliases(String city) {
    String normalized = TextNormalizer.trimToNull(city);

    if (normalized == null) {
      return List.of();
    }

    // 只处理末尾的“市”，不替换名称中间的字符。
    if (normalized.endsWith("市") && normalized.length() > 1) {
      return List.of(
        normalized,
        normalized.substring(0, normalized.length() - 1)
      );
    }

    return List.of(normalized, normalized + "市");
  }
}
