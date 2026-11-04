USE travel;

-- 删除旅游计划来源字段，手动创建和 AI 保存使用相同的计划结构。
-- 执行前完成相关代码清理，并备份数据库。

-- source 被 CHECK 约束引用，因此先删除约束，再删除字段。
-- 不删除计划记录，不改动每日安排、行程项目及其外键关系。
ALTER TABLE travel_plan
    DROP CHECK chk_travel_plan_source,
    DROP COLUMN source;