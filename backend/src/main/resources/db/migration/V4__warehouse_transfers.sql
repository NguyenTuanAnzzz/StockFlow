-- Tính năng 004-warehouse-transfers: phiếu chuyển kho (data-model.md)

-- Số phiếu không cấp lại, kể cả khi phiếu nháp bị xóa (FR-002, research R9)
create sequence transfer_number_seq;

create table stock_transfer (
    id                bigint generated always as identity primary key,
    code              varchar(20) not null,
    from_warehouse_id bigint      not null references warehouse (id),
    to_warehouse_id   bigint      not null references warehouse (id),
    document_date     date        not null,
    note              varchar(500),
    status            varchar(20) not null default 'DRAFT',
    shipped_by        bigint references app_user (id),
    shipped_at        timestamptz,
    received_by       bigint references app_user (id),
    received_at       timestamptz,
    returned_by       bigint references app_user (id),
    returned_at       timestamptz,
    return_reason     varchar(500),
    cancelled_by      bigint references app_user (id),
    cancelled_at      timestamptz,
    created_by        bigint      not null references app_user (id),
    created_at        timestamptz not null,
    updated_by        bigint      not null references app_user (id),
    updated_at        timestamptz not null,
    version           bigint      not null default 0,
    constraint stock_transfer_code_unique unique (code),
    constraint stock_transfer_two_warehouses check (from_warehouse_id <> to_warehouse_id),
    constraint stock_transfer_status check (status in ('DRAFT', 'IN_TRANSIT', 'RECEIVED', 'RETURNED', 'CANCELLED')),
    constraint stock_transfer_shipped check (
        (status in ('IN_TRANSIT', 'RECEIVED', 'RETURNED')) = (shipped_by is not null)
        and (status in ('IN_TRANSIT', 'RECEIVED', 'RETURNED')) = (shipped_at is not null)),
    constraint stock_transfer_received check (
        (status = 'RECEIVED') = (received_by is not null) and (status = 'RECEIVED') = (received_at is not null)),
    constraint stock_transfer_returned check (
        (status = 'RETURNED') = (returned_by is not null) and (status = 'RETURNED') = (returned_at is not null)),
    constraint stock_transfer_return_reason check (
        (status = 'RETURNED') = (return_reason is not null) and btrim(coalesce(return_reason, 'x')) <> ''),
    constraint stock_transfer_cancelled check (
        (status = 'CANCELLED') = (cancelled_by is not null) and (status = 'CANCELLED') = (cancelled_at is not null))
);

create index stock_transfer_from_idx on stock_transfer (from_warehouse_id, id desc);
create index stock_transfer_to_idx on stock_transfer (to_warehouse_id, id desc);
-- Kiểm khi cho kho ngừng hoạt động (FR-030)
create index stock_transfer_open_from_idx on stock_transfer (from_warehouse_id) where status in ('DRAFT', 'IN_TRANSIT');
create index stock_transfer_open_to_idx on stock_transfer (to_warehouse_id) where status = 'IN_TRANSIT';

create table stock_transfer_line (
    id                bigint generated always as identity primary key,
    transfer_id       bigint  not null references stock_transfer (id) on delete cascade,
    sku_id            bigint  not null references sku (id),
    quantity          integer not null,
    position          integer not null,
    received_quantity integer,
    loss_reason       varchar(20),
    loss_note         varchar(200),
    constraint stock_transfer_line_quantity check (quantity between 1 and 1000000),
    constraint stock_transfer_line_sku_unique unique (transfer_id, sku_id),
    constraint stock_transfer_line_received check (received_quantity between 0 and quantity),
    -- Nhận thiếu khi và chỉ khi có lý do (FR-018)
    constraint stock_transfer_line_loss check (
        coalesce(received_quantity < quantity, false) = (loss_reason is not null)),
    constraint stock_transfer_line_loss_reason check (
        loss_reason in ('MISSING', 'DAMAGED', 'SHORT_SHIPPED', 'OTHER')),
    constraint stock_transfer_line_loss_note check (
        (loss_note is null or loss_reason is not null)
        and (loss_reason is distinct from 'OTHER' or btrim(coalesce(loss_note, '')) <> ''))
);

-- Kiểm "SKU đã có chứng từ" (FR-031)
create index stock_transfer_line_sku_idx on stock_transfer_line (sku_id);
-- Bộ lọc "có hao hụt" (FR-027)
create index stock_transfer_line_loss_idx on stock_transfer_line (transfer_id) where loss_reason is not null;

-- Thẻ kho: mỗi dòng có đúng một nguồn, dòng phiếu nhập xuất hoặc dòng phiếu chuyển (research R4)
alter table stock_ledger
    alter column document_line_id drop not null,
    add column transfer_line_id bigint references stock_transfer_line (id),
    add column transfer_leg varchar(10),
    add constraint stock_ledger_source check ((document_line_id is null) <> (transfer_line_id is null)),
    add constraint stock_ledger_transfer_leg check (
        (transfer_leg is null) = (transfer_line_id is null) and transfer_leg in ('OUT', 'IN', 'RETURN')),
    add constraint stock_ledger_transfer_sign check (
        transfer_leg is null or (transfer_leg = 'OUT') = (change < 0));

-- Mỗi dòng phiếu chuyển rời kho đi tối đa một lần, rồi về một nơi tối đa một lần: kho đến hoặc lại kho đi.
create unique index stock_ledger_transfer_once on stock_ledger (transfer_line_id, (transfer_leg = 'OUT'))
    where transfer_line_id is not null;

-- Lớp chặn cuối nếu code có lỗi (research R5, constitution III)

create function stock_transfer_only_valid_steps() returns trigger
    language plpgsql as
$$
begin
    if tg_op = 'DELETE' then
        if old.status <> 'DRAFT' then
            raise exception 'stock_transfer % is not a draft', old.id;
        end if;
        return old;
    end if;

    if not ((old.status = 'DRAFT' and new.status in ('DRAFT', 'IN_TRANSIT', 'CANCELLED'))
        or (old.status = 'IN_TRANSIT' and new.status in ('RECEIVED', 'RETURNED'))) then
        raise exception 'stock_transfer % cannot go from % to %', old.id, old.status, new.status;
    end if;
    if new.code <> old.code or new.from_warehouse_id <> old.from_warehouse_id then
        raise exception 'stock_transfer % cannot change its code or source', old.id;
    end if;
    if old.status = 'IN_TRANSIT'
        and (new.to_warehouse_id, new.document_date, new.note, new.shipped_by, new.shipped_at)
            is distinct from (old.to_warehouse_id, old.document_date, old.note, old.shipped_by, old.shipped_at) then
        raise exception 'stock_transfer % content is fixed', old.id;
    end if;

    if new.status = 'RECEIVED' then
        if exists (select 1 from stock_transfer_line where transfer_id = new.id and received_quantity is null) then
            raise exception 'stock_transfer % has lines not counted', old.id;
        end if;
    elsif new.status in ('IN_TRANSIT', 'RETURNED') then
        if exists (select 1 from stock_transfer_line where transfer_id = new.id and received_quantity is not null) then
            raise exception 'stock_transfer % has lines already counted', old.id;
        end if;
    end if;
    return new;
end;
$$;

create trigger stock_transfer_steps
    before update or delete on stock_transfer
    for each row execute function stock_transfer_only_valid_steps();

-- Khi xóa phiếu nháp, phiếu đã mất trước dòng nên không tìm thấy phiếu: cho qua.
create function stock_transfer_line_only_allowed_changes() returns trigger
    language plpgsql as
$$
declare
    old_status varchar(20);
    new_status varchar(20);
begin
    if tg_op <> 'INSERT' then
        select status into old_status from stock_transfer where id = old.transfer_id;
    end if;
    if tg_op <> 'DELETE' then
        select status into new_status from stock_transfer where id = new.transfer_id;
    end if;

    -- Đang chuyển: kho đến chỉ ghi được số thực nhận và hao hụt
    if tg_op = 'UPDATE' and old_status = 'IN_TRANSIT'
        and (new.id, new.transfer_id, new.sku_id, new.quantity, new.position)
            is not distinct from (old.id, old.transfer_id, old.sku_id, old.quantity, old.position) then
        return new;
    end if;
    if old_status <> 'DRAFT' then
        raise exception 'stock_transfer % lines are fixed', old.transfer_id;
    end if;
    if new_status <> 'DRAFT' then
        raise exception 'stock_transfer % lines are fixed', new.transfer_id;
    end if;

    if tg_op = 'DELETE' then
        return old;
    end if;
    return new;
end;
$$;

create trigger stock_transfer_line_steps
    before insert or update or delete on stock_transfer_line
    for each row execute function stock_transfer_line_only_allowed_changes();
