CREATE DATABASE IF NOT EXISTS travel
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE travel;

CREATE TABLE scenic_spot (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    city VARCHAR(50) NOT NULL,
    description VARCHAR(500),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP
);

INSERT INTO scenic_spot (name, city, description)
VALUES
    ('故宫', '北京', '中国明清两代的皇家宫殿'),
    ('西湖', '杭州', '杭州著名的淡水湖景区'),
    ('外滩', '上海', '上海标志性的城市景观');