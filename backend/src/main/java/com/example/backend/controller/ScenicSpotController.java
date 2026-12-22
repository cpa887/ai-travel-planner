package com.example.backend.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import com.example.backend.common.PageResult;
import com.example.backend.common.PaginationSupport;
import com.example.backend.common.Result;
import com.example.backend.entity.ScenicSpot;
import com.example.backend.service.ScenicSpotService;

/**
 * 用户端景点接口。
 */
@RestController
@RequestMapping("/api/scenic-spots")
@RequiredArgsConstructor
public class ScenicSpotController {

  private final ScenicSpotService scenicSpotService; // 用户端景点业务服务。

  /**
   * 查询公开景点列表。
   * 示例：
   * GET /api/scenic-spots
   * GET /api/scenic-spots?city=杭州
   * GET /api/scenic-spots?city=杭州&keyword=湖&categoryId=1&tagId=2
   */
  @GetMapping
  public Result<PageResult<ScenicSpot>> list(
    @RequestParam(defaultValue = PaginationSupport.DEFAULT_PAGE) long page,
    @RequestParam(defaultValue = PaginationSupport.PUBLIC_PAGE_SIZE) long pageSize,
    @RequestParam(required = false) String city,
    @RequestParam(required = false) String keyword,
    @RequestParam(required = false) Long categoryId,
    @RequestParam(required = false) Long tagId
  ) {
    return Result.success(
      scenicSpotService.listPublic(page, pageSize, city, keyword, categoryId, tagId)
    );
  }

  /**
   * 查询公开景点详情。
   */
  @GetMapping("/{id}")
  public Result<ScenicSpot> detail(
    @PathVariable Long id
  ) {
    return Result.success(
      scenicSpotService.getPublicDetail(id)
    );
  }
}
