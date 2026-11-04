package com.example.backend.service;

import com.example.backend.dto.TravelPlanRequest;
import com.example.backend.vo.TravelPlanVO;

import java.util.List;

public interface TravelPlanService {

  /**
   * 查询当前用户的所有计划。
   */
  List<TravelPlanVO> listMyPlans(String username);

  /**
   * 查询当前用户的一份计划。
   */
  TravelPlanVO getMyPlan(String username, Long planId);

  /**
   * 创建整份计划。
   */
  TravelPlanVO create(String username, TravelPlanRequest request);

  /**
   * 修改整份计划。
   */
  TravelPlanVO update(String username, Long planId, TravelPlanRequest request);

  /**
   * 删除当前用户自己的计划。
   */
  void delete(String username, Long planId);

}
