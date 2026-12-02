# AI 旅游管理与行程规划系统

## 项目简介

面向游客、普通用户和管理员的旅游规划项目。管理员维护景点资源，用户浏览和收藏景点、手动创建旅游计划，或通过自然语言与 AI 讨论需求、生成草稿，确认后保存为自己的计划。

项目采用 Vue 3 前端、Spring Boot 业务后端和 Python FastAPI AI 服务，覆盖景点管理、用户收藏、手动行程编排、AI 多轮需求沟通、草稿编辑与正式计划保存的完整流程。

> 本项目为个人学习与实践项目，主要用于探索前后端分离架构、旅游业务功能设计及大模型在行程规划场景中的应用。

## 核心功能

### 游客和普通用户

- 游客浏览景点列表，按城市、关键词、分类和标签筛选，分页查看景点详情。
- 注册、登录、退出登录及刷新后的身份恢复。
- 修改个人资料、头像和密码；头像支持 JPG、PNG、WEBP，最大 2 MB。
- 收藏和取消收藏景点，查看个人收藏列表。
- 创建、查询、编辑和删除个人旅游计划，按天和时间段安排景点或自定义活动。
- 与 AI 进行旅游咨询、需求追问，生成、修改和重新生成行程草稿。
- 在独立草稿页面编辑、保存修改或删除草稿，处理版本冲突及未保存修改提醒。
- 将确认后的草稿保存为正式旅游计划。

### 管理端

- 景点新增、编辑、上下架及封面图片地址维护。
- 分类和标签管理、景点关联维护及关联删除保护。
- 用户查询、启用、禁用和删除，保留管理员保护规则。

普通用户不能访问管理接口；管理员不能使用普通用户的收藏、旅游计划和 AI 功能。景点封面目前使用图片地址，不提供景点图片上传。

### AI 与 SSE

1. 前端使用携带 JWT 的 fetch，向 POST /api/ai/conversations/{conversationId}/messages/stream 提交消息并读取 SSE。
2. Spring MVC 使用 SseEmitter 发送开始、处理阶段及心跳事件，调用对话业务服务。
3. Python 调用 DeepSeek，解析完整模型输出并通过 Pydantic 校验。
4. Java 执行景点、结构、版本及上下架二次校验，成功后原子更新 Redis 上下文。
5. 已验证的回复通过 delta 分段展示，complete 携带最新版本和草稿状态；前端再读取完整对话同步页面。

回复在完整结果校验通过后分段展示。生成或修改失败时保留旧草稿；断线后不自动重发消息，应先重新读取对话。后端已保存的结果可在刷新后恢复。

普通 JSON 接口采用 `Result<T>` 并保留真实 HTTP 状态；SSE 使用独立事件协议。发送聊天消息使用 SSE，新建、读取对话及草稿操作使用普通 JSON 接口。

## 架构与技术栈

~~~text
Vue / TypeScript / Vite / Pinia / Vue Router / Element Plus
  │ 普通请求使用 Axios，SSE 使用 fetch
  ▼
Spring Boot / Spring MVC / Spring Security + JWT / MyBatis-Plus
  ├── MySQL：用户、景点、分类标签、收藏、正式旅游计划
  ├── Redis：临时对话、已识别需求、草稿及版本
  ├── MinIO：用户头像
  └── Python FastAPI / Pydantic / HTTPX
        └── DeepSeek：兼容 OpenAI 格式的模型接口
~~~

浏览器只向 Java 后端提交业务请求，不直接调用 Python 或持有模型密钥。Python 不直接读写业务数据库和 Redis。

## 项目目录

~~~text
travel/
├── frontend/
│   ├── src/                Vue 前端源码
│   ├── public/             前端静态资源
│   ├── tests/              SSE 解析、传输和页面状态测试
│   ├── .env.example        前端环境变量示例
│   ├── package.json
│   ├── package-lock.json
│   └── vite.config.ts
├── backend/
│   ├── .run/               IDEA 共享运行配置（以 backend 为项目目录）
│   ├── src/main/           Spring Boot 业务代码和配置
│   ├── src/test/           Java 自动化测试
│   ├── .env.example        后端环境变量示例
│   └── pom.xml
├── ai/
│   ├── app/                模型调用、需求识别和结构校验
│   ├── tests/              Python 自动化测试
│   ├── scripts/            真实模型手动调试脚本
│   ├── main.py             FastAPI 入口
│   ├── requirements.txt    固定版本的直接依赖
│   └── .env.example        AI 服务环境变量示例
├── database/               最终建表、可选演示数据及 legacy 历史迁移
├── README.md
└── 开发日志.md
~~~

本地 minio/ 工具目录、minio-data/ 存储数据、虚拟环境、依赖目录和构建产物不提交 Git。当前没有随仓库提供 Docker Compose 或 Nginx 部署配置。

## 环境要求

| 组件 | 当前项目要求或使用方式 |
| --- | --- |
| Node.js | frontend/.nvmrc 指定 24.12.0，在 frontend 中使用 npm 和已有锁文件安装 |
| Java | JDK 26，Spring Boot 4.1.1 |
| Maven | 使用 backend/mvnw.cmd，首次运行需要下载依赖 |
| Python | 当前使用 Python 3.13，独立虚拟环境 |
| Python 依赖 | FastAPI 0.159.1、Uvicorn 0.54.0、Pydantic 2.14.1、HTTPX 0.28.1、python-dotenv 1.2.4 |
| MySQL | 8.x，当前开发环境使用 8.4；数据库名 travel |
| Redis | 本地服务，当前配置 127.0.0.1:6379、数据库 0；需支持 Lua 原子比较替换 |
| MinIO | 本地服务及 mc 客户端，API 端口 9000、控制台端口 9001 |
| DeepSeek | 可用的 API Key、模型调用权限及余额 |

下文命令采用 Windows PowerShell，各服务使用独立终端。命令中的工作目录均相对于项目根目录。

## 数据库初始化

新环境使用 MySQL 8.4，在确认没有业务表的新库中依次执行：

1. [database/001_schema.sql](database/001_schema.sql)：创建项目所需的 10 张业务表。
2. [database/002_demo_data.sql](database/002_demo_data.sql)：可选演示数据，仅在新演示库执行一次，包含 8 个景点（其中北京 6 个）、4 个分类、4 个标签及关联，不创建账号或密码。

已有开发库若已完成旧迁移 001～010，不需要执行新初始化脚本。旧迁移移动到 database/legacy/，仅供追溯和核对旧库升级，不再作为新环境执行顺序。不要对已有业务库重跑建表或演示数据脚本。

数据库脚本需手动执行，执行时应遇错停止，不使用忽略错误选项。详细说明见 [database/README.md](database/README.md)。

## 环境变量

三个 `.env.example` 只保存示例。首次配置时分别复制为同目录的 `.env`，填写本地真实值，不覆盖已有文件：

| 服务 | 本地文件 | 加载方式 |
| --- | --- | --- |
| Vue | `frontend/.env` | Vite 启动或构建时加载 |
| Spring Boot | `backend/.env` | 从工作目录导入，按 Java properties 格式解析 |
| Python | `ai/.env` | python-dotenv 根据 `config.py` 位置定位文件 |

`.env` 和 `.env.*` 已被 Git 忽略，仅 `.env.example` 例外。真实账号、密码和密钥不得写入示例、源码或 README，也不要使用 `git add -f` 强制提交本地配置。

Java 和 Python 均优先使用已有环境变量。本地迁移后应清理 IDE 或操作系统中重复的应用配置，并重新打开 IDE、终端，避免旧值覆盖 `.env`。部署时仍可直接注入环境变量。

### 前端

参考 [frontend/.env.example](frontend/.env.example)，复制为 `frontend/.env`。修改后重启 Vite；生产构建需在构建前配置。若 frontend 中另有 `.env.local` 或模式专用文件，也需检查其中是否覆盖了同名配置。

| 变量 | 默认值及说明 |
| --- | --- |
| VITE_API_BASE_URL | http://localhost:8080，不追加 /api，普通请求与 SSE 共用 |

VITE_ 变量会进入浏览器代码，只能放公开配置，不能放数据库密码、JWT 签名密钥或模型 Token。

### Spring Boot

参考 [backend/.env.example](backend/.env.example)。

`application.properties` 使用 `spring.config.import=optional:file:./.env[.properties]` 加载本地文件，启动工作目录必须为 `backend`。文件按 properties 格式解析：值不加包裹引号，反斜杠需写成 `\\`；注释单独占一行。该文件不是 shell 脚本，不使用 `export`。

| 变量 | 用途与默认值 |
| --- | --- |
| DB_USERNAME | 本地数据库账号；示例中不填写实际账号 |
| DB_PASSWORD | 数据库密码，必须配置 |
| JWT_SECRET | HS256 签名密钥，使用至少 32 字节的随机秘密值 |
| MINIO_ENDPOINT | 默认 http://localhost:9000，也是浏览器访问头像的地址 |
| MINIO_ROOT_USER / MINIO_ROOT_PASSWORD | 与本地 MinIO 服务一致的凭证，必须配置 |
| MINIO_BUCKET | 默认 travel-assets，需事先创建 |
| AI_SERVICE_BASE_URL | 默认 http://127.0.0.1:8001 |
| AI_INTERNAL_API_KEY | 必须与 Python 相同，启用 AI 功能时配置 |
| REDIS_PASSWORD | 需要与 Redis 服务端配置保持一致 |
| AI_CONVERSATION_TTL | 默认 24h，必须为正时长 |

MySQL 地址在 backend/src/main/resources/application.properties 中默认指向本机 3306 的 travel 数据库；Redis 默认使用本机 6379、数据库 0。需要覆盖这些地址时，可使用 Spring Boot 标准变量 SPRING_DATASOURCE_URL、SPRING_DATA_REDIS_HOST、SPRING_DATA_REDIS_PORT 和 SPRING_DATA_REDIS_DATABASE。

管理员账号由数据库人工配置：先通过注册页面创建专用账号，再将 app_user 表中该账号的 role 改为 ADMIN，status 保持 ACTIVE，之后重新登录。密码由注册流程加密保存，不向数据库写入明文密码。应用启动时不会自动创建管理员。

### Python AI 服务

参考 [ai/.env.example](ai/.env.example)。

| 变量 | 用途与默认值 |
| --- | --- |
| DEEPSEEK_BASE_URL | 默认 https://api.deepseek.com，调用时追加 /chat/completions |
| DEEPSEEK_MODEL | 默认 deepseek-flash，可通过配置切换 |
| DEEPSEEK_API_KEY | 本地配置实际 DeepSeek API Key |
| AI_INTERNAL_API_KEY | Java 到 Python 的内部调用密钥，与模型 Token 分开设置 |

这些配置在进程启动时读取，修改后需要重启相应服务。不要把真实凭证写进 README、示例配置或提交到 Git。

Python 通过 `load_dotenv(..., override=False)` 加载 `ai/.env`，不依赖启动工作目录。两端 `AI_INTERNAL_API_KEY` 必须完全一致，与 DeepSeek 密钥分开设置。模型请求使用非流式响应，并通过 `thinking: {type: disabled}` 关闭思考模式；前端 SSE 仍由 Java 分段发送已校验的结果。

## 本地启动

启动顺序：**MySQL → Redis → MinIO → Python FastAPI → Spring Boot → Vue**。

### 1. MySQL

启动本机 MySQL 服务，确认可以连接数据库，新环境按前述顺序初始化；已有库核对最终结构，不重跑新初始化脚本。在 `backend/.env` 中配置数据库账号、密码及其他后端必需变量。

### 2. Redis

使用已安装的 Redis。以下命令在 Redis 安装目录执行，前台运行时保持终端打开；已经作为服务运行时不要重复启动。

~~~powershell
# 仅绑定本机，供本地开发使用。
.\redis-server.exe --bind 127.0.0.1 --port 6379
~~~

在另一个终端用 redis-cli ping 检查，正常应返回 PONG。若使用带密码的 Redis 配置文件，使用对应配置启动，并给 Spring Boot 设置相同的 REDIS_PASSWORD。Redis 程序和运行数据不放入源码仓库。

### 3. MinIO

自行准备 MinIO 服务端和 mc 客户端，可放入已被忽略的 minio/ 目录。先在启动终端配置 MINIO_ROOT_USER 和 MINIO_ROOT_PASSWORD，再从项目根目录运行：

`backend/.env` 只配置 Java 连接 MinIO 的凭证，不会被 MinIO 服务端或 mc 自动读取。两边凭证需一致；若 MinIO 启动依赖 Windows 用户环境变量，请保留这些变量，或先为其启动终端提供等效配置。

~~~powershell
# 数据保存到本地忽略目录；服务只监听本机。
.\minio\minio.exe server .\minio-data --address "127.0.0.1:9000" --console-address "127.0.0.1:9001"
~~~

首次启动后，在另一个已配置相同 MinIO 环境变量的终端执行：

~~~powershell
# 配置本地客户端连接，不在命令中写死凭证。
.\minio\mc.exe alias set travel-local http://localhost:9000 $env:MINIO_ROOT_USER $env:MINIO_ROOT_PASSWORD
# 创建头像桶；修改了 MINIO_BUCKET 时需同步替换以下桶名。
.\minio\mc.exe mb --ignore-existing travel-local/travel-assets
# 当前头像返回直接访问 URL，为头像前缀配置匿名读取。
.\minio\mc.exe anonymous set download travel-local/travel-assets/avatars/
~~~

控制台地址为 http://localhost:9001。当前代码不会自动创建桶；头像前缀应仅存放允许公开访问的头像。

### 4. Python FastAPI AI 服务

从项目根目录进入 ai，首次准备环境：

~~~powershell
cd ai
# 创建独立虚拟环境；已有环境时无需重复创建。
py -3.13 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe -m pip check
~~~

填写好 `ai/.env` 后，在此终端启动：

~~~powershell
.\.venv\Scripts\python.exe -m uvicorn main:app --host 127.0.0.1 --port 8001
~~~

访问 http://127.0.0.1:8001/health 应返回 {"status":"ok"}。健康检查不会调用模型，也不代表模型 Token 或额度已验证。

### 5. Spring Boot

填写好 `backend/.env` 后，在独立终端从项目根目录执行：

~~~powershell
cd backend
.\mvnw.cmd spring-boot:run
~~~

后端默认地址为 http://localhost:8080。也可以在 IntelliJ IDEA 中运行 BackendApplication，工作目录设为项目的 `backend` 目录。已使用本地配置时，无需再在 IDEA 的环境变量栏填写 `.env` 路径或重复配置密钥。

`backend/.run/Travel AI.run.xml` 提供可选的 Python 启动配置，需要 IDE 支持 Python 运行配置并以 `backend` 为项目目录打开。其解释器和工作目录通过 `$PROJECT_DIR$/../ai` 定位同级 AI 服务；先创建 `ai/.venv` 并安装依赖。使用该配置启动 AI 时，不要再通过终端重复启动同一端口。

### 6. Vue 前端

在项目根目录的新终端执行：

~~~powershell
cd frontend
# 按 package-lock.json 安装依赖，首次运行或依赖变化时执行。
npm ci
npm run dev
~~~

使用 http://localhost:5173 访问。当前后端 CORS 允许该来源；若 Vite 因端口占用切到其他端口，先释放 5173 或同步修改 CORS 配置。浏览器使用 127.0.0.1 访问前端也属于不同来源。

## 测试与构建

自动化测试使用模拟模型、模拟传输或模拟业务依赖，不调用真实 DeepSeek，不消耗模型额度，也不能代替真实数据库、Redis、MinIO 的集成验收。

在 ai 目录执行：

~~~powershell
.\.venv\Scripts\python.exe -m pip check
.\.venv\Scripts\python.exe -m unittest discover -s tests -v
~~~

在 backend 目录执行完整 Java 测试：

~~~powershell
.\mvnw.cmd test
~~~

在独立终端从项目根目录进入 frontend，执行前端测试、检查和构建：

~~~powershell
cd frontend
node --test tests/*.test.mjs
npm run lint
npm run build
~~~

前端测试使用独立 Vite 缓存，避免覆盖开发服务的缓存。生产静态文件输出到 `frontend/dist/`。需要后端打包时，在 backend 执行 .\mvnw.cmd package。

ai/scripts/check_model.py 和 ai/scripts/check_plan.py 是手动真实模型调试脚本，不属于自动化测试；运行会产生实际模型请求。

本次迁移验证（2026-12-02）：Python 自动化测试 25 项全部通过，无失败或跳过；用户已手动验证重启后 AI 聊天及行程生成正常。本次未重新运行 Java、前端测试或构建。

以下为保留的历史完整验证记录（2026-11-04）：

| 验证项 | 数量 | 结果 |
| --- | ---: | --- |
| Java 后端测试 | 203 | 全部通过 |
| Python AI 服务测试 | 25 | 全部通过 |
| 前端测试 | 29 | 全部通过 |
| 合计 | **257** | 无失败或跳过 |
| 前端 lint | — | 通过 |
| 前端生产 build | — | 通过 |

上述历史 Java 构建有弃用 API、unchecked 和 JVM 工具警告，未影响当时测试通过。

## 演示准备与流程

演示前启动全部服务，准备一个普通用户和一个管理员。通过管理端确认演示城市有足够的已上架景点，并填写分类、标签、开放时间和建议游玩时长。可选演示脚本提供北京景点和分类标签关联；导入后仍需在页面核对，示例开放时间不代表真实营业信息。

每次演示创建新对话，避免使用已经过期的 Redis 对话。可按以下流程体验主要功能：

1. 游客浏览景点，使用城市、分类和标签筛选并查看详情。
2. 注册或登录普通用户，收藏一个景点并查看收藏列表。
3. 手动创建旅游计划，填写每日安排并保存。
4. 新建 AI 对话，发送“帮我规划一次北京旅行”，观察缺失条件追问。
5. 补充“两天、2 人、总预算 3000 元，喜欢历史文化，希望轻松一些”，观察阶段提示和回复，生成草稿。
6. 打开独立草稿页，修改名称、日期和备注，点击“保存修改”。
7. 返回原对话，请 AI 调整第一天的安排，再次查看草稿。
8. 点击“保存为我的旅游计划”，进入计划列表核对保存结果。
9. 退出普通用户，登录管理员，演示景点上下架、分类标签管理及用户管理。

演示城市可按实际数据替换；不要下架前面行程依赖的景点后再演示正式保存，除非正在演示下架校验失败场景。

## 使用说明

- AI 行程支持 1～7 天，每天 1～8 项安排，出行日期可在草稿页设置。
- 对话与草稿默认有效期为 24 小时，更新后续期；需要保留的行程请及时保存为正式旅游计划。
- “保存修改”用于更新草稿；“保存为我的旅游计划”会创建可在个人计划列表中查看和管理的正式计划。
