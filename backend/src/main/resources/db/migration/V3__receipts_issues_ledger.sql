-- Tính năng 003-receipts-issues-ledger: phiếu nhập, phiếu xuất, tồn kho, thẻ kho (data-model.md)

-- Số phiếu không cấp lại, kể cả khi phiếu nháp bị xóa (FR-004, research R9)
create sequence receipt_number_seq;
create sequence issue_number_seq;

create table stock_document (
    id             bigint generated always as identity primary key,
    code           varchar(20) not null,
    kind           varchar(10) not null,
    reason         varchar(20) not null,
    warehouse_id   bigint      not null references warehouse (id),
    supplier_id    bigint references supplier (id),
    document_date  date        not null,
    note           varchar(500),
    status         varchar(20) not null default 'DRAFT',
    compensates_id bigint references stock_document (id),
    confirmed_by   bigint references app_user (id),
    confirmed_at   timestamptz,
    cancelled_by   bigint references app_user (id),
    cancelled_at   timestamptz,
    created_by     bigint      not null references app_user (id),
    created_at     timestamptz not null,
    updated_by     bigint      not null references app_user (id),
    updated_at     timestamptz not null,
    version        bigint      not null default 0,
    constraint stock_document_code_unique unique (code),
    constraint stock_document_status check (status in ('DRAFT', 'CONFIRMED', 'CANCELLED')),
    constraint stock_document_reason_kind check (
        (kind = 'RECEIPT' and reason in ('SUPPLIER', 'OPENING', 'COMPENSATION'))
        or (kind = 'ISSUE' and reason in ('CUSTOMER', 'INTERNAL', 'DAMAGED', 'OTHER', 'COMPENSATION'))),
    constraint stock_document_supplier check ((reason = 'SUPPLIER') = (supplier_id is not null)),
    constraint stock_document_note_required check (
        reason not in ('OTHER', 'COMPENSATION') or btrim(coalesce(note, '')) <> ''),
    constraint stock_document_compensates check ((reason = 'COMPENSATION') = (compensates_id is not null)),
    constraint stock_document_confirmed check (
        (status = 'CONFIRMED') = (confirmed_by is not null) and (status = 'CONFIRMED') = (confirmed_at is not null)),
    constraint stock_document_cancelled check (
        (status = 'CANCELLED') = (cancelled_by is not null) and (status = 'CANCELLED') = (cancelled_at is not null))
);

create index stock_document_warehouse_idx on stock_document (warehouse_id, id desc);
-- Đếm phiếu nháp khi cho kho ngừng hoạt động (FR-037)
create index stock_document_draft_idx on stock_document (warehouse_id) where status = 'DRAFT';
create index stock_document_compensates_idx on stock_document (compensates_id);

create table stock_document_line (
    id          bigint generated always as identity primary key,
    document_id bigint  not null references stock_document (id) on delete cascade,
    sku_id      bigint  not null references sku (id),
    quantity    integer not null,
    position    integer not null,
    constraint stock_document_line_quantity check (quantity between 1 and 1000000),
    constraint stock_document_line_sku_unique unique (document_id, sku_id)
);

-- Kiểm "SKU đã có chứng từ" (FR-038)
create index stock_document_line_sku_idx on stock_document_line (sku_id);

create table stock (
    warehouse_id bigint not null references warehouse (id),
    sku_id       bigint not null references sku (id),
    quantity     bigint not null,
    primary key (warehouse_id, sku_id),
    constraint stock_quantity check (quantity >= 0)
);

create index stock_sku_idx on stock (sku_id);

create table stock_ledger (
    id               bigint generated always as identity primary key,
    warehouse_id     bigint      not null,
    sku_id           bigint      not null,
    document_line_id bigint      not null references stock_document_line (id),
    change           integer     not null,
    balance_after    bigint      not null,
    confirmed_by     bigint      not null references app_user (id),
    confirmed_at     timestamptz not null,
    foreign key (warehouse_id, sku_id) references stock (warehouse_id, sku_id),
    constraint stock_ledger_line_unique unique (document_line_id),
    constraint stock_ledger_change check (change <> 0),
    constraint stock_ledger_balance_after check (balance_after >= 0)
);

create index stock_ledger_order_idx on stock_ledger (warehouse_id, sku_id, id);
create index stock_ledger_time_idx on stock_ledger (warehouse_id, sku_id, confirmed_at);

-- Lớp chặn cuối nếu code có lỗi (research R4, constitution III)

create function stock_ledger_append_only() returns trigger
    language plpgsql as
$$
begin
    raise exception 'stock_ledger is append-only';
end;
$$;

create trigger stock_ledger_no_update_delete
    before update or delete on stock_ledger
    for each row execute function stock_ledger_append_only();

create trigger stock_ledger_no_truncate
    before truncate on stock_ledger
    for each statement execute function stock_ledger_append_only();

create function stock_document_only_draft_changes() returns trigger
    language plpgsql as
$$
begin
    if old.status <> 'DRAFT' then
        raise exception 'stock_document % is not a draft', old.id;
    end if;
    if tg_op = 'DELETE' then
        return old;
    end if;
    return new;
end;
$$;

create trigger stock_document_frozen
    before update or delete on stock_document
    for each row execute function stock_document_only_draft_changes();

-- Khi xóa phiếu nháp, phiếu đã mất trước dòng nên không tìm thấy phiếu: cho qua.
create function stock_document_line_only_draft_changes() returns trigger
    language plpgsql as
$$
begin
    if tg_op <> 'INSERT'
        and exists (select 1 from stock_document where id = old.document_id and status <> 'DRAFT') then
        raise exception 'stock_document % is not a draft', old.document_id;
    end if;
    if tg_op = 'DELETE' then
        return old;
    end if;
    if exists (select 1 from stock_document where id = new.document_id and status <> 'DRAFT') then
        raise exception 'stock_document % is not a draft', new.document_id;
    end if;
    return new;
end;
$$;

create trigger stock_document_line_frozen
    before insert or update or delete on stock_document_line
    for each row execute function stock_document_line_only_draft_changes();
