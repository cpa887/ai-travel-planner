package com.example.backend.service;

import com.example.backend.dto.AiPlanClientRequest.CandidateSpot;
import com.example.backend.entity.ScenicCategory;
import com.example.backend.entity.ScenicTag;
import com.example.backend.exception.BusinessException;
import com.example.backend.mapper.ScenicSpotMapper;
import com.example.backend.util.CityNameNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * 查询并组装 AI 候选景点，不调用模型、不保存计划。
 */
@Service
@RequiredArgsConstructor
public class AiCandidateService {

  private final ScenicSpotMapper scenicSpotMapper;
  private final ScenicSpotClassificationService classificationService;

  public List<CandidateSpot> listCandidates(String destination) {
    // 城市使用别名集合精确匹配，仍只查询已上架景点。
    var spots = scenicSpotMapper.selectAiCandidates(
      CityNameNormalizer.aliases(destination)
    );

    if (spots.isEmpty()) {
      throw new BusinessException(
        HttpStatus.BAD_REQUEST,
        "当前目的地没有可用的已上架景点，请调整目的地"
      );
    }

    return spots.stream()
      .map(spot -> {
        ScenicCategory category =
          classificationService.getCategory(spot.getId());

        // 标签按 ID 排序，最多提供20个，保持提示词长度可控。
        List<String> tags = classificationService.getTags(spot.getId())
          .stream()
          .sorted(Comparator.comparing(ScenicTag::getId))
          .limit(20)
          .map(ScenicTag::getName)
          .toList();

        return new CandidateSpot(
          spot.getId(),
          spot.getName(),
          spot.getCity(),
          category == null ? null : category.getName(),
          tags,
          spot.getOpeningHours(),
          spot.getSuggestedMinutes()
        );
      })
      .toList();
  }
}
