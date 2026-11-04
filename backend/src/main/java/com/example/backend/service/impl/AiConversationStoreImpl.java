package com.example.backend.service.impl;

import com.example.backend.dto.AiConversationContext;
import com.example.backend.exception.BusinessException;
import com.example.backend.service.AiConversationStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.ArrayList;
import org.springframework.data.redis.core.ScanOptions;
import java.util.Objects;

/**
 * 将对话上下文转换成 JSON，保存到 Redis。
 * 不负责调用模型或生成行程。
 */
@Service
public class AiConversationStoreImpl implements AiConversationStore {

  private final StringRedisTemplate redisTemplate;
  private final JsonMapper jsonMapper;
  private final Duration ttl;

  // 比较和写入由 Redis 一次完成，避免“检查后、写入前”发生变化。
  private static final DefaultRedisScript<Long> REPLACE_SCRIPT =
    new DefaultRedisScript<>("""
    if redis.call('GET', KEYS[1]) ~= ARGV[1] then
      return 0
    end
    redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3])
    return 1
    """, Long.class);

  public AiConversationStoreImpl(
    StringRedisTemplate redisTemplate,
    JsonMapper jsonMapper,
    @Value("${app.ai.conversation.ttl}") String ttl
  ) {
    this.redisTemplate = redisTemplate;
    this.jsonMapper = jsonMapper;
    this.ttl = DurationStyle.detectAndParse(ttl);

    // 配置错误时启动失败，避免对话刚保存就过期。
    if (this.ttl.isZero() || this.ttl.isNegative()) {
      throw new IllegalArgumentException("AI 对话有效期必须大于 0");
    }
  }

  /**
   * 保存完整上下文，同时设置过期时间。
   * 调用方必须先完成需求和草稿校验。
   */
  @Override
  public void save(AiConversationContext context) {    // 先完成序列化；转换失败时，不会覆盖 Redis 中的旧内容。
    String json = jsonMapper.writeValueAsString(context);

    // 一次操作写入内容和 TTL，避免写入成功却未设置过期时间。
    redisTemplate.opsForValue().set(
      buildKey(context.userId(), context.conversationId()),
      json,
      ttl
    );
  }

  @Override
  public AiConversationContext get(Long userId, String conversationId) {
    // 使用当前用户 ID 构造 Key，不能仅凭对话 ID 查询。
    String json = redisTemplate.opsForValue().get(
      buildKey(userId, conversationId)
    );

    if (json == null) {
      throw new BusinessException(
        HttpStatus.NOT_FOUND, "对话不存在或已过期，请新建对话"
      );
    }

    AiConversationContext context = jsonMapper.readValue(
      json, AiConversationContext.class
    );

    // 再核对内容中的归属，避免返回与 Key 不一致的数据。
    if (context == null
      || !Objects.equals(userId, context.userId())
      || !Objects.equals(conversationId, context.conversationId())) {
      throw new BusinessException(
        HttpStatus.NOT_FOUND, "对话不存在或已过期，请新建对话"
      );
    }

    return context;
  }

  @Override
  public void delete(Long userId, String conversationId) {
    // 只删除当前用户对应的 Key，不影响其他用户的对话。
    redisTemplate.delete(buildKey(userId, conversationId));
  }

  @Override
  // 分批删除用户对话；不保证与并发新建对话原子执行。
  public void deleteAllForUser(Long userId) {
    Objects.requireNonNull(userId, "用户 ID 不能为空");
    // 尾部冒号隔离用户 1 和用户 10；SCAN 避免一次 KEYS 阻塞 Redis。
    String prefix = "travel:ai:conversation:" + userId + ":";
    var options = ScanOptions.scanOptions().match(prefix + "*").count(100).build();
    List<String> batch = new ArrayList<>(100);
    try (var cursor = redisTemplate.scan(options)) {
      while (cursor.hasNext()) {
        String key = cursor.next();
        if (!key.startsWith(prefix)) {
          continue;
        }
        batch.add(key);
        if (batch.size() == 100) {
          redisTemplate.delete(batch);
          batch.clear();
        }
      }
      if (!batch.isEmpty()) {
        redisTemplate.delete(batch);
      }
    }
  }

  @Override
  // 比较完整旧 JSON 后原子替换并续期；旧值变化、删除或过期时返回 409。
  public void replace(
    AiConversationContext previous,
    AiConversationContext updated
  ) {
    // 更新不能改变对话身份或所属用户。
    if (!Objects.equals(previous.userId(), updated.userId())
      || !Objects.equals(previous.conversationId(), updated.conversationId())) {
      throw new IllegalArgumentException("更新前后的对话身份必须一致");
    }

    String previousJson = jsonMapper.writeValueAsString(previous);
    String updatedJson = jsonMapper.writeValueAsString(updated);

    // KEYS[1] 对应下面的唯一 Key；三个 ARGV 依次是旧 JSON、新 JSON、有效期毫秒数。
    // 比较与写入放在同一段 Lua 中执行，避免两个请求都读到旧值后互相覆盖。
    // previous 必须保留读取时的内容；提前修改它会导致比较的基准失真。
    Long result = redisTemplate.execute(
      REPLACE_SCRIPT,
      List.of(buildKey(previous.userId(), previous.conversationId())),
      previousJson,
      updatedJson,
      Long.toString(ttl.toMillis())
    );

    if (!Long.valueOf(1L).equals(result)) {
      throw new BusinessException(
        HttpStatus.CONFLICT,
        "对话已更新、清空或过期，请重新加载后再试"
      );
    }
  }

  private String buildKey(Long userId, String conversationId) {
    // 同时包含用户 ID 和对话 ID，隔离不同用户的上下文。
    return "travel:ai:conversation:" + userId + ":" + conversationId;
  }
}
