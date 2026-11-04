package com.example.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Spring Security 密码配置。
 */
@Configuration
public class PasswordConfig {

  /**
   * 提供密码编码器。
   * 注册时使用 encode() 保存密码哈希；
   * 登录时使用 matches() 比较用户输入的密码。
   */
  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }
}
