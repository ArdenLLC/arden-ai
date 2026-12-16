-- ============================================================================
-- Arden AI (com.yize.ardenai) v4.1 — Supabase 云同步 schema
--
-- 用法：在 Supabase Dashboard → SQL Editor → New query，
--       把本文件全部内容粘贴进去 → Run。只需运行一次；
--       本文件幂等，重复运行不会报错、不会删已有数据。
-- 详细分步说明见同目录 SUPABASE_SETUP.md。
--
-- 创建内容：
--   1. public.arden_sync — 每用户云同步表
--      kind 取值：conversation（对话）/ memory（记忆）/
--                 favorite（收藏）/ settings（设置）
--      主键 (user_id, kind, item_id)，客户端可 upsert（merge-duplicates）
--      deleted=true 为墓碑行，表示该条目已删除、需同步删除到其他设备
--   2. 索引 (user_id, kind, updated_at) — 增量拉取
--   3. 行级安全 RLS：登录用户只能读写自己的行，匿名（anon）无任何权限
--   4. public.delete_user() — 登录用户删除自己的账号与全部云端数据
--
-- 注意：API Key / 令牌绝不进本表（只存本机）；payload 只放对话/记忆/
--       收藏/设置等同步内容，且客户端在上传与下载入库前都必须先审核
--       （见 README / SUPABASE_SETUP.md 的审核说明）。
-- ============================================================================

-- pgcrypto 提供 gen_random_uuid()（旧版 Postgres 需要）。
create extension if not exists pgcrypto;

-- ----------------------------------------------------------------------------
-- 1. 云同步表
--    user_id 默认取调用者的 auth.uid()，并在账号删除时级联删除，
--    所以删账号会一并清掉该用户全部云端同步数据。
--    updated_at 由客户端写入（最后写入者胜出的冲突判定依据），
--    因此不设触发器覆盖它；未传时默认 now()。
-- ----------------------------------------------------------------------------
create table if not exists public.arden_sync (
    user_id    uuid        not null default auth.uid()
               references auth.users (id) on delete cascade,
    kind       text        not null,
    item_id    text        not null,
    payload    jsonb       not null default '{}'::jsonb,
    updated_at timestamptz not null default now(),
    deleted    boolean     not null default false,
    primary key (user_id, kind, item_id)
);

-- kind 只允许四种同步类型（表已存在时补加约束，幂等）。
do $$
begin
    if not exists (
        select 1 from pg_constraint
        where conname = 'arden_sync_kind_check'
          and conrelid = 'public.arden_sync'::regclass
    ) then
        alter table public.arden_sync
            add constraint arden_sync_kind_check
            check (kind in ('conversation', 'memory', 'favorite', 'settings'));
    end if;
end
$$;

-- 增量拉取索引：按用户 + 类型、按更新时间排序/过滤。
create index if not exists arden_sync_user_kind_updated_idx
    on public.arden_sync (user_id, kind, updated_at desc);

-- ----------------------------------------------------------------------------
-- 2. 行级安全（RLS）
--    Data API 表权限：只给 authenticated（已登录用户）；
--    anon / public 不给任何权限。RLS 策略再把每人限制在自己的行内。
-- ----------------------------------------------------------------------------
revoke all on table public.arden_sync from public;
revoke all on table public.arden_sync from anon;
grant select, insert, update, delete on table public.arden_sync to authenticated;

alter table public.arden_sync enable row level security;

drop policy if exists "arden_sync_select_own" on public.arden_sync;
create policy "arden_sync_select_own"
    on public.arden_sync
    for select
    to authenticated
    using (auth.uid() = user_id);

drop policy if exists "arden_sync_insert_own" on public.arden_sync;
create policy "arden_sync_insert_own"
    on public.arden_sync
    for insert
    to authenticated
    with check (auth.uid() = user_id);

drop policy if exists "arden_sync_update_own" on public.arden_sync;
create policy "arden_sync_update_own"
    on public.arden_sync
    for update
    to authenticated
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

drop policy if exists "arden_sync_delete_own" on public.arden_sync;
create policy "arden_sync_delete_own"
    on public.arden_sync
    for delete
    to authenticated
    using (auth.uid() = user_id);

-- ----------------------------------------------------------------------------
-- 3. 自助删除账号
--    App 用登录用户的 access token 调用 POST /rest/v1/rpc/delete_user。
--    SECURITY DEFINER 使函数能删 auth.users（authenticated 角色本身不能），
--    但它永远只删调用者自己（auth.uid()）：先删本人 arden_sync 数据，
--    再删 auth 用户（级联也会清掉残留行）。search_path 固定防劫持。
-- ----------------------------------------------------------------------------
create or replace function public.delete_user()
returns void
language plpgsql
security definer
set search_path = public, auth
as $$
begin
    if auth.uid() is null then
        raise exception 'not authenticated';
    end if;
    delete from public.arden_sync where user_id = auth.uid();
    delete from auth.users where id = auth.uid();
end;
$$;

-- 只有登录用户能调用；anon / public 一律不行。
revoke all on function public.delete_user() from public;
revoke all on function public.delete_user() from anon;
grant execute on function public.delete_user() to authenticated;

-- ============================================================================
-- 完成。接下来按 SUPABASE_SETUP.md 检查 Auth 设置
-- （Authentication → Providers → Email 开启、Confirm email 建议开启；
--   Authentication → URL Configuration 的 Site URL / Redirect URLs）。
-- ============================================================================
