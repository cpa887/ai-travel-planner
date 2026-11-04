package com.example.backend.client;

import com.example.backend.dto.AiConversationAnalyzeRequest;
import com.example.backend.dto.AiPlanClientRequest;
import com.example.backend.exception.BusinessException;
import com.example.backend.vo.AiConversationAnalyzeVO;
import com.example.backend.vo.AiPlanClientVO;
import jakarta.annotation.PreDestroy;
import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.core.JacksonException;


import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Java 调用 Python AI 服务的客户端。
 * 复用 HTTP 连接，业务服务通过它获取草稿。
 */
@Component
public class AiPlanClient {

  private final HttpClient httpClient;
  private final JsonMapper jsonMapper;
  private final Validator validator;
  private final URI generateUri;
  private final URI analyzeUri;
  private final String internalApiKey;
  private final Duration requestTimeout;

  public AiPlanClient(
    JsonMapper jsonMapper,
    Validator validator,
    @Value("${app.ai.base-url}") String baseUrl,
    @Value("${app.ai.internal-api-key}") String internalApiKey,
    @Value("${app.ai.connect-timeout}") String connectTimeout,
    @Value("${app.ai.request-timeout}") String requestTimeout
  ) {
    this.jsonMapper = jsonMapper;
    this.validator = validator;
    this.internalApiKey = internalApiKey.trim();
    this.requestTimeout = DurationStyle.detectAndParse(requestTimeout);

    // 去掉地址末尾的斜杠，再拼接 Python 内部接口路径。
    this.generateUri = URI.create(
      baseUrl.trim().replaceAll("/+$", "")
        + "/internal/travel-plans/generate"
    );

    // 需求识别与行程生成使用同一个 Python 服务。
    this.analyzeUri = URI.create(
      baseUrl.trim().replaceAll("/+$", "")
        + "/internal/conversations/analyze"
    );

    this.httpClient = HttpClient.newBuilder()
      .connectTimeout(DurationStyle.detectAndParse(connectTimeout))
      .version(HttpClient.Version.HTTP_1_1)
      // 不跟随重定向，避免把内部密钥发送到其他地址。
      .followRedirects(HttpClient.Redirect.NEVER)
      .build();
  }

  /**
   * 调用 Python 生成草稿，并主动校验返回字段。
   */
  public AiPlanClientVO generate(AiPlanClientRequest request) {
    return post(generateUri, request, AiPlanClientVO.class);
  }

  /**
   * 识别本轮旅游需求，不生成或保存行程。
   */
  public AiConversationAnalyzeVO analyze(AiConversationAnalyzeRequest request) {
    // 主动触发请求校验，避免内部调用发送不合法的数据。
    if (request == null || !validator.validate(request).isEmpty()) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST, "AI 对话识别参数不合法"
      );
    }

    return post(analyzeUri, request, AiConversationAnalyzeVO.class);
  }

  /**
   * 共用 JSON 请求逻辑，responseType 指定返回数据的 Java 类型。
   */
  private <T> T post(URI uri, Object request, Class<T> responseType) {
    if (internalApiKey.isBlank()) {
      throw new BusinessException(
        HttpStatus.SERVICE_UNAVAILABLE, "AI 服务尚未配置"
      );
    }

    try {
      HttpRequest httpRequest = HttpRequest.newBuilder(uri)
        .timeout(requestTimeout)
        .header("Content-Type", "application/json")
        .header("X-Internal-Key", internalApiKey)
        .POST(HttpRequest.BodyPublishers.ofString(
          jsonMapper.writeValueAsString(request),
          StandardCharsets.UTF_8
        ))
        .build();

      HttpResponse<String> response = httpClient.send(
        httpRequest,
        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
      );

      // 使用固定提示，不向前端透传内部服务的原始错误正文。
      switch (response.statusCode()) {
        case 200 -> {
          // 成功后继续解析。
        }
        case 429 -> throw new BusinessException(
          HttpStatus.TOO_MANY_REQUESTS,
          "模型服务限流或免费额度不足，请稍后重试"
        );
        case 504 -> throw new BusinessException(
          HttpStatus.GATEWAY_TIMEOUT, "AI 响应超时，请稍后重试"
        );
        case 401, 403, 503 -> throw new BusinessException(
          HttpStatus.SERVICE_UNAVAILABLE, "AI 服务暂时不可用，请稍后重试"
        );
        default -> throw new BusinessException(
          HttpStatus.BAD_GATEWAY, "AI 处理失败，请稍后重试"
        );
      }

      T result = jsonMapper.readValue(
        response.body(), responseType
      );

      // 主动校验返回对象，@Valid 负责递归检查嵌套字段。
      if (result == null || !validator.validate(result).isEmpty()) {
        throw new BusinessException(
          HttpStatus.BAD_GATEWAY, "AI 返回的数据不符合要求，请重试"
        );
      }

      return result;
    } catch (HttpTimeoutException exception) {
      throw new BusinessException(
        HttpStatus.GATEWAY_TIMEOUT, "AI 生成超时，请稍后重试"
      );
    } catch (IOException exception) {
      throw new BusinessException(
        HttpStatus.SERVICE_UNAVAILABLE, "无法连接 AI 服务，请稍后重试"
      );
    } catch (InterruptedException exception) {
      // 恢复中断标记，让上层正确处理线程中断。
      Thread.currentThread().interrupt();
      throw new BusinessException(
        HttpStatus.SERVICE_UNAVAILABLE, "AI 请求已中断，请稍后重试"
      );
    } catch (JacksonException exception) {
      throw new BusinessException(
        HttpStatus.BAD_GATEWAY, "AI 数据格式异常，请重试"
      );
    }
  }

  @PreDestroy
  public void shutdown() {
    httpClient.shutdownNow();    // Spring 容器关闭时释放客户端资源。
  }
}
