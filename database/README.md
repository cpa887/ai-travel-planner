# 数据库初始化

MySQL 和 PostgreSQL 各有一个名为 `travel` 的数据库。请先确认客户端连接的数据库类型、主机和端口。以下步骤仅用于新环境，遇错立即停止。已有库先备份并核对结构，避免重复建表或导入数据。

## 1. MySQL 8.4

1. 在新环境执行 [001_schema.sql](001_schema.sql)。脚本创建并选中 `travel`，建立 10 张业务表。MySQL 建表失败时，已执行的 DDL 可能仍然生效。
2. 如需少量演示景点，在刚建好的空库执行一次 [002_demo_data.sql](002_demo_data.sql)。它只写入分类、标签、景点及关联，不创建账号。
3. 为 Java 配置业务读写账号，为 Python 单独配置只读账号。两端应连接同一 MySQL 库。

> **数据丢失风险**　[003_realistic_demo_data.sql](003_realistic_demo_data.sql) 是独立的本地演示重置脚本。它显式选中 `travel`，清空全部 10 张业务表（含用户、收藏和旅游计划），再导入演示景点。常规初始化跳过它。仅在已备份、可丢弃的独立演示环境使用，运行前核对脚本中的 `USE`。它不会同步重置 PostgreSQL 或 MinIO。参见[演示资料来源](003_data_sources.md)。

### Python 只读权限

| 表 | 所需 SELECT 范围 |
| --- | --- |
| `scenic_spot`、`scenic_category`、`scenic_tag` | 景点及分类标签查询 |
| `scenic_spot_category`、`scenic_spot_tag` | 景点关联查询 |
| `app_user` | 仅需 `id`、`username`、`role`、`status`、`created_at`，用于身份校验和已删除用户检查 |

不授予 Python 写权限或密码列读取权限。普通用户通过页面注册。需要管理员时，注册专用账号，将该账号的 `app_user.role` 改为 `ADMIN`，保持 `status=ACTIVE` 后重新登录。

## 2. PostgreSQL

创建空数据库 `travel`，切换到该库，使用 AI 服务的数据库账号依次执行以下脚本。

1. [postgres/001_chat_threads.sql](postgres/001_chat_threads.sql) 创建会话表 `public.chat_threads`。
2. [postgres/002_travel_plan_drafts.sql](postgres/002_travel_plan_drafts.sql) 创建草稿表 `public.travel_plan_drafts`。草稿通过外键关联会话，删除会话会级联删除草稿。

确保该账号可以访问和读写业务表，并能在默认 schema（通常为 `public`）创建和维护表、索引等对象。启动 Python 服务时，`AsyncPostgresSaver.setup()` 自动初始化或迁移 Checkpoint 表。业务表仍需手动创建。

## 3. 检查与维护

- 对照[根目录 README](../README.md) 配置两个服务的连接参数。更换库名时，同时检查脚本中的库名、Java 数据源和 Python 配置。
- 在 `ai` 目录运行 `uv run python -m scripts.check_database` 检查数据库连接。再用测试账号验证登录、景点查询和会话恢复。
- `legacy/` 仅供旧 MySQL 库核对迁移历史。已完成旧迁移 001～010 的库无需重跑 MySQL 建表脚本。PostgreSQL 初始化单独进行。
