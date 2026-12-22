package com.example.backend.controller;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.backend.common.Result;
import com.example.backend.entity.ScenicCategory;
import com.example.backend.service.ScenicCategoryService;

/**
 * 用户端景点分类接口。
 * 该接口允许未登录用户访问。
 */
@RestController
@RequestMapping("/api/scenic-categories")
@RequiredArgsConstructor
public class ScenicCategoryController {

  private final ScenicCategoryService scenicCategoryService; // 景点分类业务服务。

  /**
   * 查询所有景点分类。
   * GET /api/scenic-categories
   */
  @GetMapping
  public Result<List<ScenicCategory>> list() {
    return Result.success(
      scenicCategoryService.listAll()
    );
  }
}
