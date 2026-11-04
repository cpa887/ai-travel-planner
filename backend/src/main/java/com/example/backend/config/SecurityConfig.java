package com.example.backend.config;

import com.example.backend.common.Result;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Spring Security 和 JWT 配置。
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {
  @Value("${app.jwt.secret}")
  private String jwtSecret; // 从环境变量读取 JWT 密钥。

  /**
   * 配置前端开发服务器访问后端接口时的跨域规则。
   */
  @Bean
  public CorsConfigurationSource corsConfigurationSource() {
    CorsConfiguration configuration = new CorsConfiguration();

    // 允许 Vue 开发服务器访问后端。
    configuration.setAllowedOrigins(
      List.of("http://localhost:5173")
    );

    // 允许的请求方法。
    configuration.setAllowedMethods(
      List.of("GET", "POST", "PUT", "DELETE", "OPTIONS")
    );

    // 允许 Authorization 和 Content-Type 等请求头。
    configuration.setAllowedHeaders(
      List.of("*")
    );

    // 当前使用 Authorization Header，不依赖 Cookie。
    configuration.setAllowCredentials(false);

    UrlBasedCorsConfigurationSource source =
      new UrlBasedCorsConfigurationSource();

    // 对所有后端路径应用这套规则。
    source.registerCorsConfiguration("/**", configuration);

    return source;
  }

  /**
   * 统一认证失败响应，不向前端暴露 JWT 解析细节。
   */
  @Bean
  public AuthenticationEntryPoint authenticationEntryPoint(JsonMapper jsonMapper) {
    return (request, response, exception) -> {
      response.setStatus(401);
      // 保留 Bearer 认证挑战头，明确接口采用的认证方式。
      response.setHeader("WWW-Authenticate", "Bearer");
      response.setCharacterEncoding(StandardCharsets.UTF_8.name());
      response.setContentType("application/json");

      // 统一错误正文，HTTP 状态仍由上面的 setStatus(401) 设置。
      Result<Void> body = Result.failure(401, "未登录或登录已失效");
      response.getWriter().write(jsonMapper.writeValueAsString(body));
    };
  }

  /**
   * 统一已认证用户权限不足时的响应。
   */
  @Bean
  public AccessDeniedHandler accessDeniedHandler(JsonMapper jsonMapper) {
    return (request, response, exception) -> {
      response.setStatus(403);
      response.setCharacterEncoding(StandardCharsets.UTF_8.name());
      response.setContentType("application/json");

      // 统一错误正文，不暴露内部权限配置。
      Result<Void> body = Result.failure(403, "无权访问该资源");
      response.getWriter().write(jsonMapper.writeValueAsString(body));
    };
  }

  /**
   * 配置接口访问规则。
   */
  @Bean
  public SecurityFilterChain securityFilterChain(
    HttpSecurity http,
    AuthenticationEntryPoint authenticationEntryPoint,
    AccessDeniedHandler accessDeniedHandler
  ) throws Exception {
    http
      .cors(Customizer.withDefaults())
      // 当前使用 JWT，不使用 Session 保存登录状态。
      .sessionManagement(session -> session
        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
      )
      // 前后端分离接口暂时关闭 CSRF。
      .csrf(csrf -> csrf.disable())

      .authorizeHttpRequests(authorize -> authorize
        // 注册、登录预留接口允许匿名访问。
        .requestMatchers("/api/auth/**").permitAll()
        // Spring Boot 错误响应转发路径允许访问
        .requestMatchers("/error").permitAll()
        // 景点、分类和标签都是用户端公开接口
        .requestMatchers("/api/scenic-spots/**").permitAll()
        .requestMatchers("/api/scenic-categories/**").permitAll()
        .requestMatchers("/api/scenic-tags/**").permitAll()
        // 用户旅游计划仅允许普通用户访问
        .requestMatchers("/api/travel-plans", "/api/travel-plans/**").hasRole("USER")
        // AI 行程推荐仅允许普通用户使用，管理员不能调用。
        .requestMatchers("/api/ai/**").hasRole("USER")
        // 收藏功能仅允许普通用户使用
        .requestMatchers("/api/favorites", "/api/favorites/**").hasRole("USER")
        // 管理员接口必须有 ADMIN 角色
        .requestMatchers("/api/admin/**").hasRole("ADMIN")
        // 其他接口后续默认要求登录。
        .anyRequest().authenticated()
      )

      // 未携带 Token 访问受保护接口时，使用统一的 401 响应。
      .exceptionHandling(exceptions -> exceptions
        .authenticationEntryPoint(authenticationEntryPoint)
        // 已登录但角色不符合接口要求时，返回统一的 403。
        .accessDeniedHandler(accessDeniedHandler)
      )

      .oauth2ResourceServer(oauth2 -> oauth2
        .authenticationEntryPoint(authenticationEntryPoint)
        .accessDeniedHandler(accessDeniedHandler)
        .jwt(jwt -> jwt
          .jwtAuthenticationConverter(jwtAuthenticationConverter())
        )
      );

    return http.build();
  }

  /**
   * 根据环境变量创建 JWT 使用的签名密钥。
   */
  @Bean
  public SecretKey jwtSecretKey() {
    return new SecretKeySpec(
      jwtSecret.getBytes(StandardCharsets.UTF_8),
      "HmacSHA256"
    );
  }

  /**
   * 用于验证登录请求携带的 JWT。
   */
  @Bean
  public JwtDecoder jwtDecoder(SecretKey secretKey) {
    return NimbusJwtDecoder
      .withSecretKey(secretKey)
      .macAlgorithm(MacAlgorithm.HS256)
      .build();
  }

  /**
   * 用于登录成功后生成 JWT。
   */
  @Bean
  public JwtEncoder jwtEncoder(SecretKey secretKey) {
    return NimbusJwtEncoder
      .withSecretKey(secretKey)
      .build();
  }

  /**
   * 把 JWT 中的 role 字段转换成 Spring Security 权限。
   * 例如：
   * role = USER  → ROLE_USER
   * role = ADMIN → ROLE_ADMIN
   */
  @Bean
  public JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtGrantedAuthoritiesConverter authoritiesConverter =
      new JwtGrantedAuthoritiesConverter();

    // 读取 JWT 中名为 role 的字段。
    authoritiesConverter.setAuthoritiesClaimName("role");

    // Spring Security 的 hasRole("ADMIN")
    // 会匹配 ROLE_ADMIN，所以这里添加前缀。
    authoritiesConverter.setAuthorityPrefix("ROLE_");
    JwtAuthenticationConverter converter =
      new JwtAuthenticationConverter();

    converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
    return converter;
  }
}
