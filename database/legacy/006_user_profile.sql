-- 第 7 天：扩展用户个人资料字段
-- 只增加字段，不删除或修改已有用户数据。

USE travel;

ALTER TABLE app_user
  ADD COLUMN email VARCHAR(255) NULL COMMENT '用户邮箱',
  ADD COLUMN avatar_url VARCHAR(500) NULL COMMENT '用户头像地址或对象标识',
  ADD COLUMN bio TEXT NULL COMMENT '个人简介';
