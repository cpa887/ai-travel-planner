package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.backend.entity.ScenicSpot;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 景点数据访问接口。
 */
@Mapper
public interface ScenicSpotMapper extends BaseMapper<ScenicSpot> {

  /**
   * 只对上架景点递增浏览量，避免并发丢失计数或覆盖其他字段。
   * 返回实际更新的行数。
   */
  @Update("""
  UPDATE scenic_spot
  SET view_count = COALESCE(view_count, 0) + 1
  WHERE id = #{id}
    AND status = 'ON_SALE'
  """)
  int incrementViewCountIfOnSale(@Param("id") Long id);

  /**
   * 查询 AI 规划候选景点。
   * 按城市别名精确匹配，仅返回已上架景点，最多30条。
   */
  @Select("""
  <script>
  SELECT s.*
  FROM scenic_spot s
  WHERE s.status = 'ON_SALE'

  <choose>
    <when test="cities != null and cities.size() > 0">
      AND s.city IN
      <foreach collection="cities" item="city"
               open="(" separator="," close=")">
        #{city}
      </foreach>
    </when>
    <otherwise>
      AND 1 = 0
    </otherwise>
  </choose>

  ORDER BY s.id ASC
  LIMIT 30
  </script>
  """)
  List<ScenicSpot> selectAiCandidates(
    @Param("cities") List<String> cities
  );
}
