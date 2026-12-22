package com.example.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.backend.entity.ScenicSpot;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;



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

}
