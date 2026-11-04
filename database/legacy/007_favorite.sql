USE travel;

-- 景点收藏表。
CREATE TABLE IF NOT EXISTS favorite (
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