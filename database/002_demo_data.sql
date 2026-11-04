-- 可选演示数据：仅在 001_schema.sql 创建的新空库中执行一次。
-- 不对已有业务库导入，不重复执行；不创建用户、管理员或预设密码。
-- 开放时间和游玩时长仅用于软件演示，不代表景点实时营业信息。
USE travel;
SET NAMES utf8mb4;
START TRANSACTION;

INSERT INTO scenic_category (name, description) VALUES
  ('自然风光', '山水、湖泊、森林等自然景观'),
  ('历史文化', '历史遗迹和文化景观'),
  ('城市地标', '代表性城市建筑和景观'),
  ('休闲度假', '适合放松休闲的景点');

INSERT INTO scenic_tag (name, description) VALUES
  ('亲子', '适合亲子出行'),
  ('拍照', '适合拍照打卡'),
  ('轻松', '适合轻松游览'),
  ('历史', '具备历史文化价值');

-- 默认上架，浏览量默认为 0；封面图片可后续由管理员填写地址。
INSERT INTO scenic_spot
  (name, city, description, opening_hours, suggested_minutes) VALUES
  ('故宫', '北京', '演示景点：历史文化参观', '演示：09:00-17:00，以官方公告为准', 180),
  ('天坛', '北京', '演示景点：古建筑与园林', '演示：09:00-17:00，以官方公告为准', 120),
  ('颐和园', '北京', '演示景点：园林与湖景', '演示：09:00-17:00，以官方公告为准', 180),
  ('北海公园', '北京', '演示景点：湖景与休闲散步', '演示：09:00-17:00，以官方公告为准', 90),
  ('景山公园', '北京', '演示景点：登高观景', '演示：09:00-17:00，以官方公告为准', 60),
  ('奥林匹克公园', '北京', '演示景点：城市地标与步行游览', '演示：09:00-17:00，以官方公告为准', 90),
  ('西湖', '杭州', '演示景点：湖景与休闲散步', '演示：开放区域以官方公告为准', 120),
  ('外滩', '上海', '演示景点：城市建筑与江景', '演示：开放区域以官方公告为准', 60);

-- 按名称建立关联，避免依赖 AUTO_INCREMENT 的具体起始值。
INSERT INTO scenic_spot_category (scenic_spot_id, category_id)
SELECT s.id, c.id FROM scenic_spot s JOIN scenic_category c ON c.name =
  CASE
    WHEN s.name IN ('故宫', '天坛', '颐和园') THEN '历史文化'
    WHEN s.name IN ('北海公园', '景山公园', '西湖') THEN '自然风光'
    ELSE '城市地标'
  END
WHERE s.name IN ('故宫', '天坛', '颐和园', '北海公园', '景山公园', '奥林匹克公园', '西湖', '外滩');

INSERT INTO scenic_spot_tag (scenic_spot_id, tag_id)
SELECT s.id, t.id FROM scenic_spot s JOIN scenic_tag t ON
  t.name = '拍照'
  OR (t.name = '历史' AND s.name IN ('故宫', '天坛', '颐和园'))
  OR (t.name = '轻松' AND s.name IN ('北海公园', '西湖', '外滩'))
  OR (t.name = '亲子' AND s.name IN ('天坛', '奥林匹克公园'))
WHERE s.name IN ('故宫', '天坛', '颐和园', '北海公园', '景山公园', '奥林匹克公园', '西湖', '外滩');

COMMIT;
