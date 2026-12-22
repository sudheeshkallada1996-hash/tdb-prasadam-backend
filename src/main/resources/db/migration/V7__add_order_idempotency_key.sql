-- A retry with the same key returns the first order instead of booking stock again.
alter table orders add column client_key varchar(64);
alter table orders add column request_hash char(64);
alter table orders add constraint orders_client_key_format
    check (client_key is null or client_key ~ '^[A-Za-z0-9_-]{8,64}$');
alter table orders add constraint orders_key_and_hash_together
    check ((client_key is null) = (request_hash is null));
create unique index orders_temple_client_key on orders (temple_id, client_key) where client_key is not null;
