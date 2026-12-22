-- ============================================================
-- 旅游规划系统 AI 会话表
-- 数据库：PostgreSQL
-- Database：travel
-- Schema：public
-- ============================================================

BEGIN;

-- 1. AI 会话业务表
-- 只保存会话元数据，实际历史消息及 Agent 状态由 LangGraph 管理。
CREATE TABLE public.chat_threads (
    -- 会话唯一标识，由 Python 使用 UUID4 生成。
    id UUID PRIMARY KEY,

    -- 对应 MySQL app_user.id，跨数据库只建立逻辑关联。
    user_id BIGINT NOT NULL,

    -- 会话标题，默认使用“新会话”。
    title VARCHAR(200) NOT NULL DEFAULT '新会话',

    -- 会话创建时间。
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- 会话最后更新时间，由应用在更新时维护。
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- 防止直接写入空字符串或仅由普通空格组成的标题。
    CONSTRAINT chk_chat_threads_title_not_blank
        CHECK (BTRIM(title) <> '')
);

-- 2. 当前用户会话列表查询索引
-- 支持按用户筛选，并按照更新时间和会话 ID 降序排列。
CREATE INDEX idx_chat_threads_user_updated_id
    ON public.chat_threads (user_id, updated_at DESC, id DESC);

-- 3. 表及字段注释
COMMENT ON TABLE public.chat_threads
    IS 'AI 会话元数据表';

COMMENT ON COLUMN public.chat_threads.id
    IS '会话唯一标识，同时作为 LangGraph 的 thread_id';

COMMENT ON COLUMN public.chat_threads.user_id
    IS '所属用户 ID，逻辑关联 MySQL app_user.id';

COMMENT ON COLUMN public.chat_threads.title
    IS '会话标题';

COMMENT ON COLUMN public.chat_threads.created_at
    IS '会话创建时间';

COMMENT ON COLUMN public.chat_threads.updated_at
    IS '会话最后更新时间';

COMMIT;