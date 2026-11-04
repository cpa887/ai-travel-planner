package com.example.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// 启动测试只验证 Bean 装配，使用假配置和模拟数据源，不依赖本机密钥或数据库。
@SpringBootTest(properties = {
  "minio.endpoint=http://127.0.0.1:9",
  "minio.access-key=test-only-user",
  "minio.secret-key=test-only-password",
  "app.jwt.secret=test-only-signing-secret-at-least-32-characters-long",
  "app.ai.internal-api-key=test-only-internal-key",
  "app.ai.base-url=http://127.0.0.1:9",
  "spring.sql.init.mode=never"
})
class BackendApplicationTests {

  @org.springframework.test.context.bean.override.mockito.MockitoBean
  private javax.sql.DataSource dataSource;

  @Test
  void contextLoads() {
  }

}
