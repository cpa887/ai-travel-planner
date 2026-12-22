package com.example.backend.common;

import java.util.List;

import com.baomidou.mybatisplus.core.metadata.IPage;

/**
 * 统一分页响应对象。
 * @param <T> 当前页记录的数据类型。
 */
public record PageResult<T>(
  List<T> records, // 当前页记录数据
  long page, // 当前页码
  long pageSize, // 每页显示条数
  long total, // 总记录数
  long pages // 总页数
) {

  /**
   * 将 MyBatis-Plus 的分页结果转换为前端接口格式。
   */
  public static <T> PageResult<T> from(IPage<T> page) {
    return new PageResult<>(
      page.getRecords(),
      page.getCurrent(),
      page.getSize(),
      page.getTotal(),
      page.getPages()
    );
  }
}
