-- Building indexes on a large table can take longer than the application's 15-second query limit.
set local statement_timeout = 0;

-- The daily collection report reads one temple's orders by when they were placed.
create index orders_temple_placed on orders (temple_id, created_at, id);
