USE travel;

-- 删除旅游计划状态字段。
-- 执行前先完成实体、响应转换、创建逻辑和前端类型的清理。

-- 一并删除引用 status 的检查约束。
-- 保留旅游计划、每日安排、行程项目及其关联关系。
ALTER TABLE travel_plan
    DROP CHECK chk_travel_plan_status,
    DROP COLUMN status;