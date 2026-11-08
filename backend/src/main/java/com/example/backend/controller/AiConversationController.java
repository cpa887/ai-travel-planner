package com.example.backend.controller;

import com.example.backend.common.Result;
import com.example.backend.dto.AiConversationMessageRequest;
import com.example.backend.dto.AiDraftDeleteRequest;
import com.example.backend.dto.AiDraftUpdateRequest;
import com.example.backend.service.AiConversationService;
import com.example.backend.service.AiConversationStreamService;
import com.example.backend.vo.AiConversationVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

/**
 * 当前用户的 AI 对话接口。
 * /api/ai/** 已由 SecurityConfig 限制为 USER 角色。
 */
@RestController
@RequestMapping("/api/ai/conversations")
@RequiredArgsConstructor
public class AiConversationController {

  private final AiConversationService conversationService;
  private final AiConversationStreamService conversationStreamService;// 注入接口，由 Spring 提供对应的实现类。

  /** 创建当前用户的临时对话，成功返回 HTTP 201。 */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Result<AiConversationVO> create(
    Authentication authentication
  ) {
    // 当前项目的 JWT subject 是用户名，沿用现有计划接口的用法。
    return Result.success(
      conversationService.create(authentication.getName())
    );
  }

  /**
   * 流式发送消息。
   * 请求仍为 JSON，响应为 SSE，不套用 Result。
   */
  @PostMapping(
    value = "/{conversationId}/messages/stream",
    consumes = MediaType.APPLICATION_JSON_VALUE,
    produces = MediaType.TEXT_EVENT_STREAM_VALUE
  )
  public ResponseEntity<SseEmitter> streamMessage(
    @PathVariable UUID conversationId,
    @Valid @RequestBody AiConversationMessageRequest request,
    Authentication authentication
  ) {
    SseEmitter emitter = conversationStreamService.stream(
      authentication.getName(),
      conversationId.toString(),
      request.content()
    );

    return ResponseEntity.ok()
      .contentType(MediaType.TEXT_EVENT_STREAM)
      .header("Cache-Control", "no-store, no-transform")      // 对话内容不缓存，并要求中间代理不要转换响应。
      .header("X-Accel-Buffering", "no")      // 告知支持该响应头的 Nginx 关闭缓冲。
      .body(emitter);
  }

  /** 读取当前用户的对话及草稿，对话不存在或已过期时返回 404。 */
  @GetMapping("/{conversationId}")
  public Result<AiConversationVO> get(
    @PathVariable UUID conversationId,    // 对话唯一标识；读取时还需结合当前登录用户，不能单独作为权限凭证。
    Authentication authentication
  ) {
    // 使用 UUID 类型接收路径参数，格式错误时由 Spring 返回 400。
    return Result.success(
      conversationService.get(
        authentication.getName(),
        conversationId.toString()
      )
    );
  }

  /**
   * 保存当前对话的草稿修改，仅更新 Redis。
   * 返回完整对话，前端同步草稿内容和新的 updatedAt。
   */
  @PutMapping("/{conversationId}/draft")
  public Result<AiConversationVO> updateDraft(
    @PathVariable UUID conversationId,
    @Valid @RequestBody AiDraftUpdateRequest request,
    Authentication authentication
  ) {
    return Result.success(
      conversationService.updateDraft(
        authentication.getName(),
        conversationId.toString(),
        request
      )
    );
  }

  /**
   * 只删除当前草稿，保留聊天消息和已识别需求。
   * 返回删除后的对话状态，draft 为 null。
   */
  @DeleteMapping("/{conversationId}/draft")
  public Result<AiConversationVO> deleteDraft(
    @PathVariable UUID conversationId,
    @Valid @RequestBody AiDraftDeleteRequest request,
    Authentication authentication
  ) {
    return Result.success(
      conversationService.deleteDraft(
        authentication.getName(),
        conversationId.toString(),
        request.updatedAt()
      )
    );
  }

  /** 删除当前用户的整个临时对话，包括消息、需求和草稿。 */
  @DeleteMapping("/{conversationId}")
  public Result<Void> delete(
    @PathVariable UUID conversationId,
    Authentication authentication
  ) {
    conversationService.delete(
      authentication.getName(),
      conversationId.toString()
    );

    // 沿用项目约定：删除返回 HTTP 200 和统一响应正文。
    return Result.success();
  }

}
