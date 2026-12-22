package com.example.backend.controller;

import java.util.List;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.example.backend.common.Result;
import com.example.backend.dto.TravelPlanRequest;
import com.example.backend.service.TravelPlanService;
import com.example.backend.vo.TravelPlanVO;

/**
 * 用户自定义旅游计划接口。
 * 所有接口都要求登录。
 * 当前用户由 JWT 的 subject 获取，不从请求参数读取 userId。
 */
@RestController
@RequestMapping("/api/travel-plans")
@RequiredArgsConstructor
public class TravelPlanController {
  private final TravelPlanService travelPlanService;

  /**
   * 创建旅游计划。
   */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED) // 创建成功返回 HTTP 201。
  public Result<TravelPlanVO> create(
    @RequestBody TravelPlanRequest request,
    Authentication authentication
  ) {
    TravelPlanVO response = travelPlanService.create(authentication.getName(), request);
    return Result.success(response);
  }

  /**
   * 查询当前用户的计划列表。
   */
  @GetMapping
  public Result<List<TravelPlanVO>> list(
    Authentication authentication
  ) {
    return Result.success(
      travelPlanService.listMyPlans(
        authentication.getName())
    );
  }

  /**
   * 查询当前用户的一份计划详情。
   */
  @GetMapping("/{id}")
  public Result<TravelPlanVO> getById(
    @PathVariable Long id,
    Authentication authentication
  ) {
    return Result.success(
      travelPlanService.getMyPlan(
        authentication.getName(),
        id)
    );
  }

  /**
   * 修改整份旅游计划。
   */
  @PutMapping("/{id}")
  public Result<TravelPlanVO> update(
    @PathVariable Long id,
    @RequestBody TravelPlanRequest request,
    Authentication authentication
  ) {
    return Result.success(
      travelPlanService.update(
        authentication.getName(),
        id,
        request)
    );
  }

  /**
   * 删除当前用户自己的计划。
   */
  @DeleteMapping("/{id}")
  public Result<Void> delete(
    @PathVariable Long id,
    Authentication authentication
  ) {
    travelPlanService.delete(
      authentication.getName(),
      id
    );
    return Result.success();
  }
}
