-- 第一版最终结构，适用于 MySQL 8.4 的全新空库。
-- 仅供初始化：不是升级脚本，不要对已有业务表执行，不要使用 --force 忽略错误。
-- 不删除现有数据库、表或数据；表已存在会报错，防止误把旧结构当作完成初始化。
-- 如需使用其他库名，请同时调整 CREATE DATABASE、USE 和后端连接配置。
CREATE DATABASE IF NOT EXISTS travel
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;
USE travel;
SET NAMES utf8mb4;

CREATE TABLE app_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(32) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    nickname VARCHAR(50) NOT NULL,
    role VARCHAR(16) NOT NULL DEFAULT 'USER',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    email VARCHAR(255) NULL COMMENT '用户邮箱',
    avatar_url VARCHAR(500) NULL COMMENT '用户头像地址',
    bio TEXT NULL COMMENT '个人简介',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    UNIQUE KEY uk_app_user_username (username),

    CONSTRAINT chk_app_user_role
        CHECK (role IN ('USER', 'ADMIN')),

    CONSTRAINT chk_app_user_status
        CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

CREATE TABLE scenic_spot (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    city VARCHAR(50) NOT NULL,
    description VARCHAR(500),
    address VARCHAR(255) NULL COMMENT '景点地址',
    detail TEXT NULL COMMENT '详细描述',
    opening_hours VARCHAR(255) NULL COMMENT '开放时间',
    suggested_minutes INT NULL COMMENT '推荐游玩时长，分钟',
    cover_image_url VARCHAR(500) NULL COMMENT '封面图片地址',
    status VARCHAR(20) NOT NULL DEFAULT 'ON_SALE' COMMENT 'ON_SALE、OFF_SALE',
    view_count BIGINT NOT NULL DEFAULT 0 COMMENT '浏览量',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

CREATE TABLE scenic_category (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,

    -- 分类名称
    name VARCHAR(100) NOT NULL,

    -- 分类描述
    description VARCHAR(500) NULL,

    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    -- 分类名称不能重复
    CONSTRAINT uk_scenic_category_name
        UNIQUE (name)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

CREATE TABLE scenic_tag (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,

    -- 标签名称
    name VARCHAR(100) NOT NULL,

    -- 标签描述
    description VARCHAR(500) NULL,

    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    -- 标签名称不能重复
    CONSTRAINT uk_scenic_tag_name
        UNIQUE (name)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

CREATE TABLE scenic_spot_category (
    -- 一个景点只能绑定一个分类
    scenic_spot_id BIGINT NOT NULL,

    category_id BIGINT NOT NULL,

    PRIMARY KEY (scenic_spot_id),

    CONSTRAINT fk_spot_category_spot
        FOREIGN KEY (scenic_spot_id)
        REFERENCES scenic_spot(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_spot_category_category
        FOREIGN KEY (category_id)
        REFERENCES scenic_category(id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

CREATE TABLE scenic_spot_tag (
    scenic_spot_id BIGINT NOT NULL,

    tag_id BIGINT NOT NULL,

    -- 同一个景点不能重复绑定同一个标签
    PRIMARY KEY (scenic_spot_id, tag_id),

    CONSTRAINT fk_spot_tag_spot
        FOREIGN KEY (scenic_spot_id)
        REFERENCES scenic_spot(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_spot_tag_tag
        FOREIGN KEY (tag_id)
        REFERENCES scenic_tag(id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

CREATE TABLE travel_plan (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    plan_name VARCHAR(100) NOT NULL,
    destination VARCHAR(100) NOT NULL,
    start_date DATE NULL,
    travel_days INT NOT NULL,
    budget DECIMAL(12, 2) NULL,
    description VARCHAR(2000) NULL,

    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    -- 查询当前用户的计划时使用。
    INDEX idx_travel_plan_user (user_id),

    CONSTRAINT fk_travel_plan_user
        FOREIGN KEY (user_id) REFERENCES app_user(id),

    CONSTRAINT chk_travel_plan_name
        CHECK (CHAR_LENGTH(TRIM(plan_name)) > 0),
    CONSTRAINT chk_travel_plan_destination
        CHECK (CHAR_LENGTH(TRIM(destination)) > 0),
    CONSTRAINT chk_travel_plan_days
        CHECK (travel_days > 0),
    CONSTRAINT chk_travel_plan_budget
        CHECK (budget IS NULL OR budget >= 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

CREATE TABLE plan_day (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    plan_id BIGINT NOT NULL,
    day_number INT NOT NULL,
    plan_date DATE NULL,
    description VARCHAR(1000) NULL,

    -- 同一个计划不能出现两个“第 1 天”。
    CONSTRAINT uk_plan_day_number
        UNIQUE (plan_id, day_number),

    -- 删除计划时，自动删除其每日安排。
    CONSTRAINT fk_plan_day_plan
        FOREIGN KEY (plan_id) REFERENCES travel_plan(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_plan_day_number
        CHECK (day_number > 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

CREATE TABLE plan_item (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    plan_day_id BIGINT NOT NULL,
    time_period VARCHAR(20) NOT NULL,

    -- 午餐、休息、交通等活动不需要关联景点。
    scenic_spot_id BIGINT NULL,

    title VARCHAR(200) NOT NULL,
    note VARCHAR(1000) NULL,
    sort_order INT NOT NULL DEFAULT 1,

    INDEX idx_plan_item_day_order (plan_day_id, sort_order),

    -- 删除某一天时，自动删除当天的所有行程项目。
    CONSTRAINT fk_plan_item_day
        FOREIGN KEY (plan_day_id) REFERENCES plan_day(id)
        ON DELETE CASCADE,

    -- 如果将来物理删除景点，保留活动标题和备注，只解除关联。
    CONSTRAINT fk_plan_item_scenic_spot
        FOREIGN KEY (scenic_spot_id) REFERENCES scenic_spot(id)
        ON DELETE SET NULL,

    CONSTRAINT chk_plan_item_time_period
        CHECK (
            time_period IN ('MORNING', 'NOON', 'AFTERNOON', 'EVENING')
        ),
    CONSTRAINT chk_plan_item_title
        CHECK (CHAR_LENGTH(TRIM(title)) > 0),
    CONSTRAINT chk_plan_item_sort_order
        CHECK (sort_order > 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

CREATE TABLE favorite (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,

    -- 收藏所属用户。
    user_id BIGINT NOT NULL,

    -- 被收藏的景点。
    scenic_spot_id BIGINT NOT NULL,

    -- 收藏创建时间。
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- 防止同一用户重复收藏同一个景点。
    CONSTRAINT uk_favorite_user_scenic_spot
        UNIQUE (user_id, scenic_spot_id),

    -- 查询用户收藏列表时使用。
    INDEX idx_favorite_user_created (user_id, created_at),

    -- 查询某个景点收藏状态时使用。
    INDEX idx_favorite_scenic_spot (scenic_spot_id),

    -- 删除用户时自动删除该用户的收藏。
    CONSTRAINT fk_favorite_user
        FOREIGN KEY (user_id) REFERENCES app_user(id)
        ON DELETE CASCADE,

    -- 景点下架不会删除收藏记录。
    -- 不设置 ON DELETE CASCADE。
    CONSTRAINT fk_favorite_scenic_spot
        FOREIGN KEY (scenic_spot_id) REFERENCES scenic_spot(id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;
