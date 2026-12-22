package com.example.backend.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.backend.common.PaginationSupport;

/**
 * MyBatis-Plus 分页配置。
 */
@Configuration
public class MybatisPlusConfig {

  @Bean
  public MybatisPlusInterceptor mybatisPlusInterceptor() {
    MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();

    // 使用 MySQL 分页，在数据库中完成分页查询。
    PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.MYSQL);

    // 每页最多查询 100 条，避免一次请求返回过多数据。
    pagination.setMaxLimit(PaginationSupport.MAX_PAGE_SIZE);

    // 请求页码超过总页数时返回空记录，不自动跳回第一页。
    pagination.setOverflow(false);

    interceptor.addInnerInterceptor(pagination);

    return interceptor;
  }
}
