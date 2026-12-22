-- ============================================================
-- 旅游规划系统 AI 旅游计划草稿表
-- 数据库：PostgreSQL
-- Database：travel
-- Schema：public
-- ============================================================

BEGIN;

-- 1. 旅游计划草稿表
-- 每个 AI 会话最多保留一份最新草稿，支持用户手动修改和 AI 继续调整。
CREATE TABLE public.travel_plan_drafts (
    -- 草稿唯一标识，由 Python 使用 UUID4 生成。
    id UUID PRIMARY KEY,

    -- 所属 AI 会话。
    thread_id UUID NOT NULL,

    -- 完整的结构化旅游计划草稿。
    content JSONB NOT NULL,

    -- 乐观锁版本号，首次创建为 1，每次成功修改后加 1。
    version INTEGER NOT NULL DEFAULT 1,

    -- 草稿创建时间。
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- 草稿最后更新时间，由应用在更新时维护。
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- 一个会话最多只能拥有一份当前草稿。
    CONSTRAINT uk_travel_plan_drafts_thread_id
        UNIQUE (thread_id),

    -- 删除会话时，自动删除对应的旅游计划草稿。
    CONSTRAINT fk_travel_plan_drafts_thread_id
        FOREIGN KEY (thread_id)
        REFERENCES public.chat_threads (id)
        ON DELETE CASCADE,

    -- 草稿内容必须是 JSON 对象，具体业务字段由 Python 校验。
    CONSTRAINT chk_travel_plan_drafts_content_object
        CHECK (jsonb_typeof(content) = 'object'),

    -- 草稿版本号必须为正整数。
    CONSTRAINT chk_travel_plan_drafts_version_positive
        CHECK (version >= 1)
);

-- 2. 表及字段注释
COMMENT ON TABLE public.travel_plan_drafts
    IS 'AI 会话当前可编辑的旅游计划草稿';

COMMENT ON COLUMN public.travel_plan_drafts.id
    IS '草稿唯一标识，由 Python 使用 UUID4 生成';

COMMENT ON COLUMN public.travel_plan_drafts.thread_id
    IS '所属 AI 会话 ID，每个会话最多一份草稿';

COMMENT ON COLUMN public.travel_plan_drafts.content
    IS '完整的结构化旅游计划草稿 JSON';

COMMENT ON COLUMN public.travel_plan_drafts.version
    IS '草稿乐观锁版本号，每次成功修改后递增';

COMMENT ON COLUMN public.travel_plan_drafts.created_at
    IS '草稿创建时间';

COMMENT ON COLUMN public.travel_plan_drafts.updated_at
    IS '草稿最后更新时间';

COMMIT;