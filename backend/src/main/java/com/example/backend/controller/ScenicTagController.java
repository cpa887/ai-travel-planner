package com.example.backend.controller;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.backend.common.Result;
import com.example.backend.entity.ScenicTag;
import com.example.backend.service.ScenicTagService;

/**
 * 用户端景点标签接口。
 * 该接口允许未登录用户访问。
 */
@RestController
@RequestMapping("/api/scenic-tags")
@RequiredArgsConstructor
public class ScenicTagController {

  private final ScenicTagService scenicTagService; // 景点标签业务服务。

  /**
   * 查询所有景点标签。
   * GET /api/scenic-tags
   */
  @GetMapping
  public Result<List<ScenicTag>> list() {
    return Result.success(
      scenicTagService.listAll()
    );
  }
}
