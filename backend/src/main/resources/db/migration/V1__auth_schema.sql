-- Tính năng 001-auth-rbac: người dùng, refresh token, nhật ký bảo mật (data-model.md)

create table app_user (
    id                       bigint generated always as identity primary key,
    email                    varchar(254) not null unique,
    password_hash            varchar(100) not null,
    full_name                varchar(100) not null,
    role                     varchar(20)  not null check (role in ('ADMIN', 'MANAGER', 'STAFF')),
    status                   varchar(20)  not null default 'ACTIVE' check (status in ('ACTIVE', 'LOCKED')),
    must_change_password     boolean      not null default true,
    temp_password_expires_at timestamptz,
    failed_login_count       integer      not null default 0 check (failed_login_count >= 0),
    login_blocked_until      timestamptz,
    created_by               bigint references app_user (id),
    created_at               timestamptz  not null default now(),
    updated_at               timestamptz  not null default now(),
    -- email luôn lưu dạng đã chuẩn hóa (trim + chữ thường), để UNIQUE không phân biệt hoa thường (FR-004)
    constraint app_user_email_normalized check (email = lower(btrim(email)))
);

-- Đúng một Admin (FR-003a, research R8)
create unique index app_user_single_admin on app_user (role) where role = 'ADMIN';

create table refresh_token (
    id         bigint generated always as identity primary key,
    user_id    bigint      not null references app_user (id),
    token_hash char(64)    not null unique,
    created_at timestamptz not null,
    expires_at timestamptz not null,
    user_agent varchar(255)
);

create index refresh_token_user_id_idx on refresh_token (user_id);

create table security_event (
    id             bigint generated always as identity primary key,
    type           varchar(40)  not null,
    actor_id       bigint references app_user (id),
    target_user_id bigint references app_user (id),
    target_email   varchar(254),
    ip_address     varchar(45),
    detail         varchar(255),
    occurred_at    timestamptz  not null default now()
);

create index security_event_occurred_at_idx on security_event (occurred_at desc);
create index security_event_target_user_idx on security_event (target_user_id);
create index security_event_type_idx on security_event (type);

-- Nhật ký chỉ ghi thêm: không ai sửa, xóa được, kể cả Admin (FR-030)
create function security_event_append_only() returns trigger
    language plpgsql as
$$
begin
    raise exception 'security_event is append-only';
end;
$$;

create trigger security_event_no_update_delete
    before update or delete on security_event
    for each row execute function security_event_append_only();

create trigger security_event_no_truncate
    before truncate on security_event
    for each statement execute function security_event_append_only();
