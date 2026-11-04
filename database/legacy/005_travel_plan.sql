USE travel;

-- 旅游计划主表：记录计划基本信息和所属用户。
CREATE TABLE IF NOT EXISTS travel_plan (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    plan_name VARCHAR(100) NOT NULL,
    destination VARCHAR(100) NOT NULL,
    start_date DATE NULL,
    travel_days INT NOT NULL,
    budget DECIMAL(12, 2) NULL,
    description VARCHAR(2000) NULL,

    -- 第六天创建的计划由后端固定设置为 MANUAL。
    source VARCHAR(20) NOT NULL DEFAULT 'MANUAL',

    -- 暂定 DRAFT 为草稿，后续完成安排后可使用 PLANNED。
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',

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
        CHECK (budget IS NULL OR budget >= 0),
    CONSTRAINT chk_travel_plan_source
        CHECK (source IN ('MANUAL', 'AI_GENERATED')),
    CONSTRAINT chk_travel_plan_status
        CHECK (status IN ('DRAFT', 'PLANNED'))
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- 每日安排表：一个计划可以包含多天。
CREATE TABLE IF NOT EXISTS plan_day (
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


-- 行程项目表：每天可以添加多个景点或自定义活动。
CREATE TABLE IF NOT EXISTS plan_item (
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