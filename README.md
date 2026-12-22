# AI 旅游管理与行程规划系统

基于 Vue 3、Spring Boot 和 FastAPI 的旅游规划平台，集景点检索与收藏、个人行程管理、AI 辅助规划和后台资源管理于一体。

[核心功能](#核心功能) · [AI 规划机制](#ai-规划机制) · [系统架构](#系统架构) · [本地部署](#本地环境) · [测试与检查](#测试与检查)

## 项目简介

系统提供两种行程编排方式。用户可以从空白计划开始，按天添加景点和活动，也可以通过多轮对话让 AI 生成一份可编辑的行程草稿。两种方式共用行程编辑器，支持设置出行日期、预算、每日安排和活动备注。

AI 规划直接使用站内景点库。管理员维护的景点资料和上下架状态会影响可供规划的候选景点。用户可以手动调整草稿，再让 AI 基于最新保存的版本继续修改。确认后的行程作为独立记录保存到「我的计划」，删除原会话不会影响正式计划。

## 核心功能

### 景点与个人行程

- **景点探索**　按城市、关键词、分类和标签筛选景点，查看地址、开放时间、推荐游玩时长等信息。游客可直接浏览，登录后可收藏景点。
- **行程编排**　按天和时间段组织活动，搜索并关联站内景点，自定义交通、餐饮、休息等安排。
- **计划管理**　集中查看、编辑和删除手动创建或从 AI 草稿保存的正式计划。
- **账号管理**　支持注册、登录、身份恢复、个人资料维护、头像上传和密码修改。

### AI 旅游助手

- **多轮咨询**　结合对话历史回答旅游问题，规划前确认目的地、天数、人数、总预算和偏好。
- **多会话管理**　不同会话可同时生成流式回复，支持自由切换、历史恢复、重命名和删除。
- **草稿编辑**　支持生成、局部调整和重新规划，也可以手动编辑或删除草稿。编辑器提供未保存提醒和版本冲突提示。

### 管理后台

- **景点维护**　新增和编辑景点，维护封面地址、开放时间、建议游玩时长及上下架状态。
- **分类与标签**　维护分类、标签及景点关联，删除前检查关联关系。
- **用户管理**　查询、启用、禁用和删除用户。管理员与普通用户使用不同的功能入口和接口权限。

## AI 规划机制

系统采用 LangChain 单 Agent 架构，通过 LangGraph 保存会话状态。Agent 根据当前请求选择工具，普通旅游咨询可直接回复，无需创建行程。

| 工具 | 职责 |
| --- | --- |
| `search_spots` | 查询站内已上架景点，为推荐和行程编排提供候选项。 |
| `get_plan_draft` | 读取当前会话的最新草稿，获取用户手动保存的修改和版本信息。 |
| `submit_plan_draft` | 提交完整行程，校验行程结构、景点关联和草稿版本后保存。 |

新生成的行程只能关联本轮查询到的景点。修改草稿时可以保留原有景点，新增或替换的景点需要重新查询。AI 行程最多支持 **7 天，每天 8 项活动**。交通、餐饮等自定义活动可以不关联景点。

## 系统架构

浏览器分别请求两个服务。Spring Boot 签发 JWT，前端用同一枚 Bearer Token 访问两端的受保护接口。

~~~text
Vue 3 + TypeScript + Pinia + Vue Router + Element Plus（Vite）
├── Spring Boot :8080 · Spring Security / MyBatis-Plus
│   ├── MySQL       用户、景点、分类、标签、收藏、正式计划
│   └── MinIO       用户头像
└── FastAPI :8001 · LangChain / LangGraph / SQLAlchemy
    ├── MySQL       只读查询用户身份和景点
    ├── PostgreSQL  会话、草稿、Checkpoint
    └── DeepSeek    旅游咨询与行程规划
~~~

### 一次 AI 请求的处理流程

1. 前端创建会话，用会话 ID 区分不同对话。发送消息时通过 fetch 携带 JWT，直接请求 Python 的 `POST /api/v1/chat`。服务先校验身份和会话归属。
2. 单个旅游规划 Agent 通过 LangGraph 按会话 ID 保存和恢复 Checkpoint。前端分别管理各会话的生成状态，切换会话时可继续接收其他会话的回复。
3. FastAPI 通过 SSE 向前端推送事件。`message` 传递回复片段，`draft` 携带本轮生成的草稿，`done` 表示正常结束，`error` 表示流内异常。
4. 草稿保存在 PostgreSQL，可手动编辑、删除或让 AI 继续修改。遇到 HTTP 409 版本冲突时，先保留本地改动，再重新读取最新草稿并核对。
5. “保存修改”更新草稿。“保存为我的旅游计划”由前端调用 Java 创建正式计划，结果写入 MySQL。若有未保存修改，先保存草稿。
6. 删除会话时清理对应 Checkpoint，草稿随会话级联删除。Python 启动且 Agent 可用时，会对照 MySQL 用户记录清理已删除用户遗留的会话。禁用账号不会触发这项删除。

### 项目目录

| 目录 | 内容 |
| --- | --- |
| [frontend/](frontend/) | Vue 页面、组件、状态管理与接口封装在 `src/` |
| [backend/](backend/) | Java 业务代码与配置在 `src/main/`，使用 Maven Wrapper |
| [ai/](ai/) | 入口 `app/main.py`，Agent 和工具在 `app/agents/`，业务模块在 `app/modules/`，数据库连接在 `app/infra/` |
| [ai/scripts/](ai/scripts/) | 数据库、鉴权、会话与草稿等手动检查脚本 |
| [database/](database/README.md) | MySQL 初始化及演示数据、PostgreSQL 业务表脚本 |

## 本地环境

以下命令使用 Windows PowerShell。各服务在独立终端运行，默认从仓库根目录开始。

- Java 使用 JDK 26、Spring Boot 4.1.1 和仓库内的 `mvnw.cmd`。
- Python 使用 uv 和 Python 3.14（项目要求 ≥ 3.14），依赖由 `ai/pyproject.toml` 和 `ai/uv.lock` 管理。
- 前端使用 Node.js 24.12.0（见 `frontend/.nvmrc`）和 npm。
- 准备 MySQL 8.4、PostgreSQL、MinIO 服务端和 mc 客户端。真实 AI 对话还需要可用的 DeepSeek API Key 和调用额度。

### 1. 初始化数据库

启动 MySQL 和 PostgreSQL，按[数据库说明](database/README.md)准备两个独立的 `travel` 库。已有环境先核对表结构，不要重跑初始化脚本。

1. 在 MySQL 执行 [001_schema.sql](database/001_schema.sql)。如需演示景点，可在新空库执行一次 [002_demo_data.sql](database/002_demo_data.sql)。**跳过 `003_realistic_demo_data.sql`，它会清空用户、收藏、计划等业务数据。**
2. 为 Java 准备 MySQL 业务读写账号。为 Python 单独准备只读账号，允许查询五张景点相关表和 `app_user` 的必要身份字段。具体授权范围见[只读权限](database/README.md#python-只读权限)。
3. 在 PostgreSQL 创建并连接 `travel`，依次执行 [001_chat_threads.sql](database/postgres/001_chat_threads.sql) 和 [002_travel_plan_drafts.sql](database/postgres/002_travel_plan_drafts.sql)。Python 启动时会自动维护 Checkpoint 表，需具备相应建表和迁移权限。

### 2. 准备 MinIO

已有共享 MinIO 服务时，直接复用现有实例，为本项目单独准备头像桶和访问凭证。将 `backend/.env` 中的地址、桶名和凭证改为对应值。无需在项目目录中存放 MinIO 程序或数据，也无需重复启动服务。

如需新建本地实例，以下示例假设 MinIO 和 mc 位于 `minio/` 目录。在启动终端设置 `MINIO_ROOT_USER` 和 `MINIO_ROOT_PASSWORD`。MinIO 不会读取 Java 的环境文件。

~~~powershell
.\minio\minio.exe server .\minio-data --address "127.0.0.1:9000" --console-address "127.0.0.1:9001"
~~~

在另一个已设置相同凭证的终端创建桶，并允许浏览器读取公开头像。若修改桶名，需同步修改下列命令与 Java 配置。

~~~powershell
.\minio\mc.exe alias set travel-local http://localhost:9000 $env:MINIO_ROOT_USER $env:MINIO_ROOT_PASSWORD
.\minio\mc.exe mb --ignore-existing travel-local/travel-assets
.\minio\mc.exe anonymous set download travel-local/travel-assets/avatars/
~~~

控制台位于 <http://localhost:9001>。`avatars/` 下只存放可公开访问的图片。

### 3. 配置环境变量

分别将 [backend/.env.example](backend/.env.example)、[ai/.env.example](ai/.env.example)、[frontend/.env.example](frontend/.env.example) 复制为各自目录下的 `.env`。保留已有配置。真实凭证、令牌和本地公钥文件不要提交到仓库。

**共用 JWT**　两端的 `JWT_SECRET` 填写完全相同的高强度随机字符串，建议使用至少 32 字节随机数据生成的十六进制字符串。Java 使用 HS256 签名，签发者为 `travel-api`。Python 的 `JWT_ISSUER` 必须与之匹配。Python 校验令牌后还会查询 MySQL，检查用户身份、角色及账号状态。

| 配置文件 | 变量与说明 |
| --- | --- |
| `backend/.env` | `DB_USERNAME`、`DB_PASSWORD` 使用 MySQL 读写账号。默认连接 `localhost:3306/travel`，可通过 `SPRING_DATASOURCE_URL` 覆盖 JDBC 地址。填写 `JWT_SECRET`。 |
| `backend/.env` | `MINIO_ENDPOINT=http://localhost:9000`，`MINIO_BUCKET=travel-assets`。填写与 MinIO 一致的 `MINIO_ROOT_USER`、`MINIO_ROOT_PASSWORD`。 |
| `ai/.env` | 配置 `JWT_SECRET`、`JWT_ISSUER`、`DEEPSEEK_API_KEY` 和 `DEEPSEEK_MODEL`（默认 `deepseek-flash`）。 |
| `ai/.env` | `MYSQL_HOST`、`MYSQL_PORT`、`MYSQL_NAME` 指向 Java 使用的库，`MYSQL_USER`、`MYSQL_PASSWORD` 使用只读账号。非 TLS 认证需要服务器 RSA 公钥时，将 `MYSQL_PUBLIC_KEY_PATH` 指向可信的本地公钥文件，建议使用绝对路径。 |
| `ai/.env` | `POSTGRES_HOST`、`POSTGRES_PORT`、`POSTGRES_NAME` 默认指向 `127.0.0.1:5432/travel`。填写 `POSTGRES_USER`、`POSTGRES_PASSWORD`，业务和 Checkpoint 连接池可先保留示例值。 |
| `ai/.env` | `CORS_ALLOWED_ORIGINS=["http://localhost:5173"]`，按 JSON 数组填写。 |
| `frontend/.env` | `VITE_API_BASE_URL=http://localhost:8080`，`VITE_AI_API_BASE_URL=http://localhost:8001`。两个地址都不追加 `/api`。所有 `VITE_` 变量均对浏览器可见。 |

Java 从工作目录按 properties 格式加载 `.env`，值不要加包裹引号，反斜杠需转义。Python 通过 Pydantic Settings 加载 `ai/.env`。配置变更后重启对应服务，若未生效，检查终端和 IDE 的同名环境变量。前端生产配置需在构建前设置。

## 启动三个服务

确认数据库和 MinIO 已启动。首次运行 Maven、uv 和 npm 需要下载依赖。

**终端一 · Spring Boot**

~~~powershell
cd backend
.\mvnw.cmd spring-boot:run
~~~

默认地址为 <http://localhost:8080>。使用 IDE 时将工作目录设为 `backend`。

**终端二 · FastAPI**

~~~powershell
cd ai
uv sync --locked
uv run python -m app.main
~~~

首次启动或依赖变化时执行同步。uv 管理 `ai/.venv`，无需手动激活。Windows 下请使用上述模块入口，它为 psycopg 异步连接设置 `SelectorEventLoop`。直接用 Uvicorn 默认入口会绕过此设置。

访问 <http://127.0.0.1:8001/health> 应返回 `{"status":"ok"}`。此接口不调用模型。若 Agent 初始化失败，服务仍可启动，基础会话和草稿管理可用，但对话、历史消息读取和会话删除依赖 Agent，启动清理也会跳过。请检查启动日志和模型配置。

**终端三 · Vue**

~~~powershell
cd frontend
npm ci
npm run dev
~~~

首次运行或锁文件变化时执行 `npm ci`。浏览器打开 <http://localhost:5173>。若端口或主机名变化，需同步核对 Java 和 Python 的跨域配置。

## 测试与检查

仓库不包含三个服务的自动化测试目录。安装依赖后，可在对应目录执行以下构建和环境检查，再启动服务进行手动验证。

| 工作目录 | 命令 |
| --- | --- |
| `backend` | `.\mvnw.cmd compile` 检查 Java 源码编译 |
| `ai` | `uv lock --check` 检查锁文件与项目依赖声明是否一致 |
| `frontend` | `npm run lint`，再运行 `npm run build`，产物位于 `dist/` |

### 手动检查

- 在 `ai` 目录执行 `uv run python -m scripts.check_database` 核对两端数据库连接。用 `uv run python -m scripts.check_jwt` 按提示输入 Java 登录令牌，检查跨服务鉴权。
- 注册普通测试账号，上传头像、查询并收藏景点，手动创建计划。管理员需要先注册专用账号，再按[数据库说明](database/README.md)设置角色并重新登录。
- 在两个会话中分别提问，切换查看流式回复。选择有已上架景点的城市生成行程，手动修改后让 AI 继续调整，再保存到“我的计划”。重启服务后核对历史消息、草稿和正式计划。真实模型请求会消耗额度。
- 删除验证仅使用独立测试账号和测试数据。删除测试用户后，在 Agent 可用时重启 Python，核对该用户的会话、草稿及 Checkpoint 已清理，其他用户数据保持不变。
