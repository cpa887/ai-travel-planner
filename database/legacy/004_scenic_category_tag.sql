-- 第 5 天数据库脚本
-- 景点分类与标签
--
-- 执行顺序：
-- 001_init.sql
-- 002_user.sql
-- 003_scenic_spot_management.sql
-- 004_scenic_category_tag.sql

USE travel;

-- =========================
-- 1. 景点分类表
-- =========================

CREATE TABLE IF NOT EXISTS scenic_category (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,

    -- 分类名称
    name VARCHAR(100) NOT NULL,

    -- 分类描述
    description VARCHAR(500) NULL,

    -- 分类状态：ACTIVE 或 INACTIVE
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',

    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    -- 分类名称不能重复
    CONSTRAINT uk_scenic_category_name
        UNIQUE (name)
);

-- =========================
-- 2. 景点标签表
-- =========================

CREATE TABLE IF NOT EXISTS scenic_tag (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,

    -- 标签名称
    name VARCHAR(100) NOT NULL,

    -- 标签描述
    description VARCHAR(500) NULL,

    -- 标签状态：ACTIVE 或 INACTIVE
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',

    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    -- 标签名称不能重复
    CONSTRAINT uk_scenic_tag_name
        UNIQUE (name)
);

-- =========================
-- 3. 景点与分类关联表
-- =========================

CREATE TABLE IF NOT EXISTS scenic_spot_category (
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
);

-- =========================
-- 4. 景点与标签关联表
-- =========================

CREATE TABLE IF NOT EXISTS scenic_spot_tag (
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
);

-- =========================
-- 5. 演示分类
-- =========================

INSERT INTO scenic_category (name, description)
VALUES
    ('自然风光', '山水、湖泊、森林等自然景观'),
    ('历史文化', '历史遗迹和文化景观'),
    ('城市地标', '代表性城市建筑和景观'),
    ('主题乐园', '主题娱乐和亲子游乐场所'),
    ('休闲度假', '适合放松休闲的度假景点'),
    ('美食街区', '特色餐饮和夜间消费街区')
ON DUPLICATE KEY UPDATE
    description = VALUES(description);

-- =========================
-- 6. 演示标签
-- =========================

INSERT INTO scenic_tag (name, description)
VALUES
    ('情侣', '适合情侣出行'),
    ('亲子', '适合亲子出行'),
    ('拍照', '适合拍照打卡'),
    ('夜景', '适合夜间游览'),
    ('轻松', '适合轻松游览'),
    ('徒步', '适合步行游览'),
    ('历史', '具备历史文化价值'),
    ('美食', '周边美食丰富')
ON DUPLICATE KEY UPDATE
    description = VALUES(description);