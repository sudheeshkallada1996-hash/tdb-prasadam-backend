-- Building indexes on a large table can take longer than the application's 15-second query limit.
set local statement_timeout = 0;

alter table orders drop constraint orders_status_check;
alter table orders add constraint orders_status_check
    check (status in ('CONFIRMED', 'COLLECTED', 'CANCELLED'));

-- Each index matches one search and ends with id, so a page is read in order without sorting.
create index orders_temple_newest on orders (temple_id, id desc);
create index orders_temple_phone on orders (temple_id, phone, id desc);
create index orders_temple_date on orders (temple_id, collection_date, id desc);
create index orders_temple_status on orders (temple_id, status, id desc);
