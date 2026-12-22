-- One row per item and collection date. A null limit means unlimited.
create table daily_stock (
    item_id      bigint      not null references items (id),
    stock_date   date        not null,
    daily_limit  integer     check (daily_limit >= 0),
    booked       bigint      not null default 0 check (booked >= 0),
    created_at   timestamptz not null default now(),
    updated_at   timestamptz not null default now(),
    primary key (item_id, stock_date),
    constraint daily_stock_not_oversold check (booked <= daily_limit)
);

-- Count orders placed before stock was tracked.
insert into daily_stock (item_id, stock_date, booked)
select l.item_id, o.collection_date, sum(l.quantity)
from orders o
join order_lines l on l.order_id = o.id
where o.status = 'CONFIRMED'
group by l.item_id, o.collection_date;
