package com.example.backend.service;

import com.example.backend.service.impl.AiConversationStoreImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AiConversationCleanupTest {
  @SuppressWarnings("unchecked")
  private Cursor<String> cursor(List<String> keys) {
    Cursor<String> cursor = mock(Cursor.class);
    var iterator = keys.iterator();
    when(cursor.hasNext()).thenAnswer(call -> iterator.hasNext());
    when(cursor.next()).thenAnswer(call -> iterator.next());
    return cursor;
  }

  @Test
  void deletesAllUserKeysInBoundedBatchesWithoutTouchingOtherUsers() {
    var redis = mock(StringRedisTemplate.class);
    var store = new AiConversationStoreImpl(redis, JsonMapper.builder().build(), "24h");
    List<String> keys = new ArrayList<>();
    for (int i = 0; i < 205; i++) keys.add("travel:ai:conversation:1:" + i);
    // 即使游标给出相似前缀，也不能误删用户 10 的数据。
    keys.add("travel:ai:conversation:10:other");
    var cursor = cursor(keys);
    when(redis.scan(any(ScanOptions.class))).thenReturn(cursor);
    List<List<String>> deleted = new ArrayList<>();
    when(redis.delete(anyCollection())).thenAnswer(call -> {
      Collection<String> batch = call.getArgument(0);
      deleted.add(List.copyOf(batch));
      return (long) batch.size();
    });
    store.deleteAllForUser(1L);
    ArgumentCaptor<ScanOptions> options = ArgumentCaptor.forClass(ScanOptions.class);
    verify(redis).scan(options.capture());
    assertEquals("travel:ai:conversation:1:*", options.getValue().getPattern());
    assertEquals(List.of(100, 100, 5), deleted.stream().map(List::size).toList());
    assertEquals(new HashSet<>(keys.subList(0, 205)),
      new HashSet<>(deleted.stream().flatMap(List::stream).toList()));
    verify(cursor).close();
    verify(redis, never()).keys(anyString());
  }

  @Test
  void noConversationsIsSuccessfulAndClosesCursor() {
    var redis = mock(StringRedisTemplate.class);
    var cursor = cursor(List.of());
    when(redis.scan(any(ScanOptions.class))).thenReturn(cursor);
    new AiConversationStoreImpl(redis, JsonMapper.builder().build(), "24h").deleteAllForUser(1L);
    verify(redis, never()).delete(anyCollection());
    verify(cursor).close();
  }

  @Test
  void deletionFailurePropagatesToCallerAndClosesCursor() {
    var redis = mock(StringRedisTemplate.class);
    var cursor = cursor(List.of("travel:ai:conversation:1:test"));
    when(redis.scan(any(ScanOptions.class))).thenReturn(cursor);
    when(redis.delete(anyCollection())).thenThrow(new IllegalStateException("simulated failure"));
    var store = new AiConversationStoreImpl(redis, JsonMapper.builder().build(), "24h");
    assertThrows(IllegalStateException.class, () -> store.deleteAllForUser(1L));
    verify(cursor).close();
  }

  @Test
  void missingUserIdCannotTriggerScan() {
    var redis = mock(StringRedisTemplate.class);
    var store = new AiConversationStoreImpl(redis, JsonMapper.builder().build(), "24h");
    assertThrows(NullPointerException.class, () -> store.deleteAllForUser(null));
    verifyNoInteractions(redis);
  }
}
