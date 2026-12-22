package com.example.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import com.example.backend.common.PageResult;
import com.example.backend.common.PaginationSupport;
import com.example.backend.common.Result;
import com.example.backend.dto.ScenicSpotRequest;
import com.example.backend.entity.ScenicSpot;
import com.example.backend.service.ScenicSpotService;

/**
 * 管理员景点管理接口。
 * 所有接口路径都以 /api/admin/scenic-spots 开头，
 */
@RestController
@RequestMapping("/api/admin/scenic-spots")
@RequiredArgsConstructor
public class AdminScenicSpotController {

  private final ScenicSpotService scenicSpotService; // 管理员景点业务服务。

  /**
   * 管理员新增景点。
   */
  @PostMapping
  public Result<ScenicSpot> create(
    @Valid @RequestBody ScenicSpotRequest request
  ) {
    return Result.success(
      scenicSpotService.create(request)
    );
  }

  /**
   * 管理员查询景点列表。
   * 上架和下架景点都会返回。
   */
  @GetMapping
  public Result<PageResult<ScenicSpot>> list(
    @RequestParam(defaultValue = PaginationSupport.DEFAULT_PAGE) long page,
    @RequestParam(defaultValue = PaginationSupport.ADMIN_PAGE_SIZE) long pageSize,
    @RequestParam(required = false) String city,
    @RequestParam(required = false) String keyword
  ) {
    return Result.success(
      scenicSpotService.listForAdmin(page, pageSize, city, keyword)
    );
  }

  /**
   * 管理员修改景点。
   */
  @PutMapping("/{id}")
  public Result<ScenicSpot> update(
    @PathVariable Long id,
    @Valid @RequestBody ScenicSpotRequest request
  ) {
    return Result.success(
      scenicSpotService.update(id, request)
    );
  }

  /**
   * 管理员上架景点。
   */
  @PutMapping("/{id}/online")
  public Result<ScenicSpot> putOnline(
    @PathVariable Long id
  ) {
    return Result.success(
      scenicSpotService.putOnline(id)
    );
  }

  /**
   * 管理员下架景点。
   */
  @DeleteMapping("/{id}")
  public Result<ScenicSpot> takeOffline(
    @PathVariable Long id
  ) {
    return Result.success(
      scenicSpotService.takeOffline(id)
    );
  }
}
