-- 删除分类、标签的状态字段。
-- 执行前须备份数据库，并完成前后端相关代码清理。
-- 保留景点 scenic_spot 的 status 字段。

USE travel;

ALTER TABLE scenic_category
    DROP COLUMN status;

ALTER TABLE scenic_tag
    DROP COLUMN status;