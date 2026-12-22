-- A retry with the same key returns the first item instead of failing with a duplicate name.
alter table items add column client_key varchar(64);
alter table items add column request_hash char(64);
alter table items add constraint items_client_key_format
    check (client_key is null or client_key ~ '^[A-Za-z0-9_-]{8,64}$');
alter table items add constraint items_key_and_hash_together
    check ((client_key is null) = (request_hash is null));
create unique index items_temple_client_key on items (temple_id, client_key) where client_key is not null;
