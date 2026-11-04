# AI 旅游管理与行程规划系统

## 项目简介

面向游客、普通用户和管理员的旅游规划项目。管理员维护景点资源，用户浏览和收藏景点、手动创建旅游计划，或通过自然语言与 AI 讨论需求、生成草稿，确认后保存为自己的计划。

项目采用 Vue 前端、Spring Boot 业务后端和 Python FastAPI AI 服务。数据库、接口及业务代码独立设计，参考项目仅用于了解旅游业务方向。

**第一版已完成（2026-10-23）**：在下文功能范围与限制内，自动化回归、核心人工验收、真实 AI 演示及空库初始化已通过。逐日开发内容、实际测试结果和验证边界见 [开发日志.md](开发日志.md)。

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
2. Spring MVC 使用 SseEmitter 发送开始、处理阶段及心跳事件，复用现有对话业务服务。
3. Python 调用 ModelScope，解析完整模型输出并通过 Pydantic 校验。
4. Java 执行景点、结构、版本及上下架二次校验，成功后原子更新 Redis 上下文。
5. 已验证的回复通过 delta 分段展示，complete 携带最新版本和草稿状态；前端再读取完整对话同步页面。

这不是模型原始 Token 直通。前端不接收模型思考过程、原始 JSON 或内部密钥。生成或修改失败时保留旧草稿；断线后不自动重发消息，应先重新读取对话。后端已保存的结果可在刷新后恢复。

普通 JSON 接口采用 Result<T> 并保留真实 HTTP 状态；SSE 使用独立事件协议。发送聊天消息统一使用 SSE；原非流式消息接口 POST /api/ai/conversations/{conversationId}/messages 已删除。新建、读取对话及草稿操作仍使用普通 JSON 接口。旧公开表单生成接口 /api/ai/travel-plans/generate 已删除。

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
        └── ModelScope：兼容 OpenAI 格式的模型接口
~~~

浏览器只向 Java 后端提交业务请求，不直接调用 Python 或持有模型密钥。Python 不直接读写业务数据库和 Redis。项目未引入 WebFlux、Agent 框架或向量数据库。

## 项目目录

~~~text
travel/
├── src/                    Vue 前端源码
├── public/                 前端静态资源
├── tests/                  前端 SSE 解析、传输和页面状态测试
├── backend/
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
├── .env.example            前端环境变量示例
├── package.json
├── package-lock.json
├── README.md
└── 开发日志.md
~~~

本地 minio/ 工具目录、minio-data/ 存储数据、虚拟环境、依赖目录和构建产物不提交 Git。当前没有随仓库提供 Docker Compose 或 Nginx 部署配置。

## 环境要求

| 组件 | 当前项目要求或使用方式 |
| --- | --- |
| Node.js | .nvmrc 指定 24.12.0，使用 npm 和已有锁文件安装 |
| Java | JDK 26，Spring Boot 4.1.1 |
| Maven | 使用 backend/mvnw.cmd，首次运行需要下载依赖 |
| Python | 当前使用 Python 3.13，独立虚拟环境 |
| Python 依赖 | FastAPI 0.159.1、Uvicorn 0.54.0、Pydantic 2.14.1、HTTPX 0.28.1 |
| MySQL | 8.x，当前开发环境使用 8.4；数据库名 travel |
| Redis | 本地服务，当前配置 127.0.0.1:6379、数据库 0；需支持 Lua 原子比较替换 |
| MinIO | 本地服务及 mc 客户端，API 端口 9000、控制台端口 9001 |
| ModelScope | 可用的 API Token 和具备调用权限的模型 |

下文命令采用 Windows PowerShell，各服务使用独立终端。命令中的工作目录均相对于项目根目录。

## 数据库初始化

数据库脚本已按第一版最终结构整理。新环境使用 MySQL 8.4，在确认没有业务表的新库中依次执行：

1. [database/001_schema.sql](database/001_schema.sql)：直接创建当前的 10 张表，不再先添加后删除废弃字段。
2. [database/002_demo_data.sql](database/002_demo_data.sql)：可选演示数据，仅在新演示库执行一次，包含 8 个景点（其中北京 6 个）、4 个分类、4 个标签及关联，不创建账号或密码。

已有开发库若已完成旧迁移 001～010，不需要执行新初始化脚本。旧迁移移动到 database/legacy/，仅供追溯和核对旧库升级，不再作为新环境执行顺序。不要对已有业务库重跑建表或演示数据脚本。

最终结构已删除计划来源和状态、分类和标签状态，保留用户状态和景点上下架。删除计划仍级联删除每日安排和项目，收藏仍随用户删除；用户计划由业务服务先删除，未改变现有外键行为。

项目没有自动迁移工具。详细执行边界见 [database/README.md](database/README.md)。新脚本已做静态结构核对，用户也已在独立测试库执行两份脚本，确认无报错及表和示例数据数量正确；客户端应遇错停止，不使用忽略错误选项。

## 环境变量

三个 .env.example 都只保存示例，真实值放在本机环境变量或 IDE 运行配置。Java 和 Python 当前不会自动加载 .env；仅复制示例文件不能完成这两个服务的配置。通过终端设置变量时，必须在启动相应服务的同一个终端中设置。

### 前端

参考根目录 [.env.example](.env.example)。需要覆盖默认值时，复制为根目录 .env.local，修改后重启 Vite；生产构建需在构建前配置。

| 变量 | 默认值及说明 |
| --- | --- |
| VITE_API_BASE_URL | http://localhost:8080，不追加 /api，普通请求与 SSE 共用 |

VITE_ 变量会进入浏览器代码，只能放公开配置，不能放数据库密码、JWT 签名密钥或模型 Token。

### Spring Boot

参考 [backend/.env.example](backend/.env.example)。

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

管理员账号由数据库人工配置：先通过注册页面创建专用账号，再将 app_user 表中该账号的 role 改为 ADMIN，status 保持 ACTIVE，之后重新登录。密码由注册流程加密保存，不向数据库写入明文密码。应用启动时不再自动创建管理员。

### Python AI 服务

参考 [ai/.env.example](ai/.env.example)。

| 变量 | 用途与默认值 |
| --- | --- |
| MODELSCOPE_BASE_URL | 默认 https://api-inference.modelscope.cn/v1 |
| MODELSCOPE_MODEL | 默认 Qwen/Qwen3.5-35B-A3B，需确认账号有调用权限 |
| MODELSCOPE_API_KEY | 本地配置实际 ModelScope Token |
| AI_INTERNAL_API_KEY | Java 到 Python 的内部调用密钥，与模型 Token 分开设置 |

这些配置在进程启动时读取，修改后需要重启相应服务。不要把真实凭证写进 README、示例配置或提交到 Git。

## 本地启动

启动顺序：**MySQL → Redis → MinIO → Python FastAPI → Spring Boot → Vue**。

### 1. MySQL

启动本机 MySQL 服务，确认可以连接数据库，新环境按前述顺序初始化；已有库核对最终结构，不重跑新初始化脚本。运行后端的终端或 IDE 中需配置数据库账号、密码及其他后端必需变量。

### 2. Redis

使用已安装的 Redis。以下命令在 Redis 安装目录执行，前台运行时保持终端打开；已经作为服务运行时不要重复启动。

~~~powershell
# 仅绑定本机，供本地开发使用。
.\redis-server.exe --bind 127.0.0.1 --port 6379
~~~

在另一个终端用 redis-cli ping 检查，正常应返回 PONG。若使用带密码的 Redis 配置文件，使用对应配置启动，并给 Spring Boot 设置相同的 REDIS_PASSWORD。Redis 程序和运行数据不放入源码仓库。

### 3. MinIO

自行准备 MinIO 服务端和 mc 客户端，可放入已被忽略的 minio/ 目录。先在启动终端配置 MINIO_ROOT_USER 和 MINIO_ROOT_PASSWORD，再从项目根目录运行：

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

在此终端配置 Python 所需环境变量后启动：

~~~powershell
.\.venv\Scripts\python.exe -m uvicorn main:app --host 127.0.0.1 --port 8001
~~~

访问 http://127.0.0.1:8001/health 应返回 {"status":"ok"}。健康检查不会调用模型，也不代表模型 Token 或额度已验证。

### 5. Spring Boot

在配置好后端环境变量的独立终端，从项目根目录执行：

~~~powershell
cd backend
.\mvnw.cmd spring-boot:run
~~~

后端默认地址为 http://localhost:8080。也可以在 IntelliJ IDEA 中配置相同环境变量，运行 BackendApplication。

### 6. Vue 前端

在项目根目录的新终端执行：

~~~powershell
# 按 package-lock.json 安装依赖，首次运行或依赖变化时执行。
npm ci
npm run dev
~~~

使用 http://localhost:5173 访问。当前后端 CORS 允许该来源；若 Vite 因端口占用切到其他端口，先释放 5173 或同步修改 CORS 配置。浏览器使用 127.0.0.1 访问前端也属于不同来源。

## 测试与构建

自动化测试使用模拟模型、模拟传输或模拟业务依赖，不调用真实 ModelScope，不消耗模型额度，也不能代替真实数据库、Redis、MinIO 的集成验收。

在 ai 目录执行：

~~~powershell
.\.venv\Scripts\python.exe -m pip check
.\.venv\Scripts\python.exe -m unittest discover -s tests -v
~~~

在 backend 目录执行完整 Java 测试：

~~~powershell
.\mvnw.cmd test
~~~

在项目根目录执行前端测试、检查和构建：

~~~powershell
node --test tests/*.test.mjs
npm run lint
npm run build
~~~

前端测试使用独立 Vite 缓存，避免覆盖开发服务的缓存。生产静态文件输出到 dist/。需要后端打包时，在 backend 执行 .\mvnw.cmd package。

ai/scripts/check_model.py 和 ai/scripts/check_plan.py 是手动真实模型调试脚本，不属于自动化测试；运行会产生实际模型请求。本次验证（2026-11-04）：Java 203 个、Python 25 个、前端 29 个，共 257 个测试全部通过，无失败或跳过；前端 lint 与生产 build 均通过。Java 构建有弃用 API、unchecked 和 JVM 工具警告，不影响本次测试通过。

## 演示准备与流程

演示前启动全部服务，准备一个普通用户和一个管理员。通过管理端确认演示城市有足够的已上架景点，并填写分类、标签、开放时间和建议游玩时长。可选演示脚本提供北京景点和分类标签关联；导入后仍需在页面核对，示例开放时间不代表真实营业信息。

每次演示创建新对话，不复用可能已经过期的 Redis 对话。以下步骤可重复执行；真实 AI 闭环和分项页面操作的人工反馈见开发日志，不代表全新环境部署已验收：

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

## 第一版范围与已接受限制

- 对话与草稿仅保存在 Redis，默认有效期 24 小时，成功写入上下文时续期，只保留最近 20 条消息。没有永久聊天记录和历史对话列表。
- AI 草稿按当前结构限制为 1～7 天、每天 1～8 项安排。模型质量、限流、超时及额度取决于提供方，通过测试不能保证每次自然语言理解都准确。
- SSE 先报告阶段，完整结果校验并保存后再分段显示回复；不能在模型仍生成结构化结果时直接展示原始内容。
- 临时“保存修改”只更新 Redis；“保存为我的旅游计划”才写入 MySQL。
- 正式保存只有页面内重复点击保护，没有服务端创建幂等机制。刷新、重新进入、多标签页或响应丢失后再次保存，仍可能创建重复计划，此行为已接受。
- 日期在草稿页手动维护。AI 修改按天编号保留已有日期，但不承诺通过聊天查询或修改日期；重新生成不继承旧日期。
- 景点列表与 AI 共用有限的“市”后缀别名处理，不是完整行政区划库。
- 当前对话 ID 保存在浏览器本地，另一浏览器登录后不会自动恢复原对话；没有跨浏览器当前对话索引。
- 删除用户提交后会尝试清理该用户全部 Redis 对话；清理失败记录日志并依赖 TTL 兜底，不提供跨数据库和 Redis 的原子删除保证。
- 不做景点图片上传、酒店餐厅预订、支付订单、地图天气、真实路线距离、Token 刷新、Agent 自主工具调用、RAG 或向量数据库。
- 第一版完成指当前功能范围内的验收通过，不代表已完成生产部署、压力测试或所有并发竞态实验；具体自动化与人工验证边界见开发日志。
