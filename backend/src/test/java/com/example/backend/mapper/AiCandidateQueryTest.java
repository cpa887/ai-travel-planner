package com.example.backend.mapper;

import com.example.backend.util.CityNameNormalizer;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 使用真实 MyBatis 动态 SQL 解析器验证查询和参数绑定，不连接数据库。
 */
class AiCandidateQueryTest {

  private BoundSql query(List<String> cities)
    throws NoSuchMethodException {
    var method = ScenicSpotMapper.class.getMethod(
      "selectAiCandidates", List.class
    );
    String script = String.join("\n", method.getAnnotation(Select.class).value());
    var parameters = new HashMap<String, Object>();
    parameters.put("cities", cities);
    return new XMLLanguageDriver()
      .createSqlSource(new Configuration(), script, java.util.Map.class)
      .getBoundSql(parameters);
  }

  private String sql(BoundSql bound) {
    return bound.getSql().replaceAll("\\s+", " ").trim();
  }

  private List<Object> values(BoundSql bound) {
    // foreach 参数由 MyBatis 生成，检查真实绑定值而不依赖生成的参数名。
    var parameters = SystemMetaObject.forObject(bound.getParameterObject());
    return bound.getParameterMappings().stream().map(mapping -> {
      String name = mapping.getProperty();
      return bound.hasAdditionalParameter(name)
        ? bound.getAdditionalParameter(name) : parameters.getValue(name);
    }).toList();
  }

  @Test
  void commonCityFormsBindTheSameExactNames() throws Exception {
    for (String city : List.of("北京", "北京市", " 北京市 ")) {
      var bound = query(CityNameNormalizer.aliases(city));
      String sql = sql(bound);
      assertTrue(sql.contains("s.city IN"));
      assertFalse(sql.contains("s.city ="));
      assertFalse(sql.toUpperCase().contains("LIKE"));
      assertEquals(2, values(bound).size());
      assertEquals(Set.of("北京", "北京市"), Set.copyOf(values(bound)));
      assertTrue(sql.contains("s.status = 'ON_SALE'"));
      assertTrue(sql.endsWith("ORDER BY s.id ASC LIMIT 30"));
    }
  }

  @Test
  void candidateQueryUsesOnlyCityAndSaleStatus() throws Exception {
    var bound = query(List.of("杭州", "杭州市"));
    String sql = sql(bound);
    assertFalse(sql.contains("scenic_spot_tag"));
    assertFalse(sql.contains("scenic_spot_category"));
    assertFalse(sql.contains("1 = 0"));
    assertTrue(sql.contains("s.status = 'ON_SALE'"));
    assertEquals(List.of("杭州", "杭州市"), values(bound));
  }

  @Test
  void missingCitiesCannotQueryAllCities() throws Exception {
    for (boolean useNull : List.of(true, false)) {
      var bound = query(useNull ? null : List.of());
      assertTrue(sql(bound).contains("AND 1 = 0"));
      assertFalse(sql(bound).contains("s.city IN"));
      assertTrue(values(bound).isEmpty());
    }
  }

  @Test
  void cityInputCannotBecomeSql() throws Exception {
    String input = "北京' OR 1=1 --";
    var bound = query(CityNameNormalizer.aliases(input));
    assertFalse(sql(bound).contains(input));
    assertEquals(List.of(input, input + "市"), values(bound));
  }

  @Test
  void normalizerHandlesEmptyInputAndOnlyChangesTrailingSuffix() {
    assertEquals(List.of(), CityNameNormalizer.aliases(null));
    assertEquals(List.of(), CityNameNormalizer.aliases("   "));
    assertEquals(List.of("杭州", "杭州市"), CityNameNormalizer.aliases("杭州"));
    assertEquals(List.of("杭州市", "杭州"), CityNameNormalizer.aliases("杭州市"));
    // 不移除名称中间的“市”，也不把区县地址缩短成一个城市名。
    assertEquals(List.of("北京市朝阳区", "北京市朝阳区市"),
      CityNameNormalizer.aliases("北京市朝阳区"));
  }
}
