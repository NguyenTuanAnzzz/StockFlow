-- Tính năng 002-warehouse-catalog: kho, phân người vào kho, sản phẩm, SKU, nhà cung cấp (data-model.md)

-- Tìm kiếm không dấu (research R5)
create extension if not exists unaccent;
create extension if not exists pg_trgm;

-- unaccent() không phải immutable nên không dùng được trong cột sinh và index; bọc lại với từ điển cố định
create function immutable_unaccent(text) returns text
    language sql immutable parallel safe strict as
$$
select public.unaccent('public.unaccent'::regdictionary, $1)
$$;

create table warehouse (
    id         bigint generated always as identity primary key,
    code       varchar(20)  not null,
    name       varchar(100) not null check (btrim(name) <> ''),
    address    varchar(255) not null check (btrim(address) <> ''),
    status     varchar(20)  not null default 'ACTIVE' check (status in ('ACTIVE', 'INACTIVE')),
    created_by bigint       not null references app_user (id),
    created_at timestamptz  not null,
    updated_by bigint       not null references app_user (id),
    updated_at timestamptz  not null,
    version    bigint       not null default 0,
    -- Tên ràng buộc được GlobalExceptionHandler nhận ra để trả WAREHOUSE_CODE_TAKEN
    constraint warehouse_code_unique unique (code),
    constraint warehouse_code_format check (code = upper(code) and code ~ '^[A-Z0-9-]{2,20}$')
);

create table warehouse_assignment (
    warehouse_id bigint      not null references warehouse (id),
    user_id      bigint      not null references app_user (id),
    assigned_by  bigint      not null references app_user (id),
    assigned_at  timestamptz not null,
    primary key (warehouse_id, user_id)
);

-- Lấy nhanh các kho của một người (research R1, FR-012)
create index warehouse_assignment_user_idx on warehouse_assignment (user_id);

create table product (
    id          bigint generated always as identity primary key,
    name        varchar(150)  not null check (btrim(name) <> ''),
    description varchar(1000),
    status      varchar(20)   not null default 'ACTIVE' check (status in ('ACTIVE', 'INACTIVE')),
    search_text text generated always as (lower(immutable_unaccent(name))) stored,
    created_by  bigint        not null references app_user (id),
    created_at  timestamptz   not null,
    updated_by  bigint        not null references app_user (id),
    updated_at  timestamptz   not null,
    version     bigint        not null default 0
);

create index product_search_idx on product using gin (search_text gin_trgm_ops);

create table sku (
    id          bigint generated always as identity primary key,
    product_id  bigint       not null references product (id),
    code        varchar(40)  not null,
    variant     varchar(100) not null check (btrim(variant) <> ''),
    unit        varchar(20)  not null check (btrim(unit) <> ''),
    status      varchar(20)  not null default 'ACTIVE' check (status in ('ACTIVE', 'INACTIVE')),
    search_text text generated always as (lower(immutable_unaccent(code || ' ' || variant))) stored,
    created_by  bigint       not null references app_user (id),
    created_at  timestamptz  not null,
    updated_by  bigint       not null references app_user (id),
    updated_at  timestamptz  not null,
    version     bigint       not null default 0,
    -- Tên ràng buộc được GlobalExceptionHandler nhận ra để trả SKU_CODE_TAKEN
    constraint sku_code_unique unique (code),
    constraint sku_code_format check (code = upper(code) and code ~ '^[A-Z0-9-]{3,40}$')
);

create index sku_product_idx on sku (product_id);
create index sku_search_idx on sku using gin (search_text gin_trgm_ops);

create table supplier (
    id           bigint generated always as identity primary key,
    name         varchar(150) not null check (btrim(name) <> ''),
    phone        varchar(30)  not null,
    -- Chỉ giữ chữ số để tìm theo số điện thoại bất kể cách viết (research R5)
    phone_digits varchar(15) generated always as (regexp_replace(phone, '[^0-9]', '', 'g')) stored,
    address      varchar(255),
    status       varchar(20)  not null default 'ACTIVE' check (status in ('ACTIVE', 'INACTIVE')),
    search_text  text generated always as (lower(immutable_unaccent(name))) stored,
    created_by   bigint       not null references app_user (id),
    created_at   timestamptz  not null,
    updated_by   bigint       not null references app_user (id),
    updated_at   timestamptz  not null,
    version      bigint       not null default 0
);

create index supplier_search_idx on supplier using gin (search_text gin_trgm_ops);
create index supplier_phone_idx on supplier using gin (phone_digits gin_trgm_ops);
