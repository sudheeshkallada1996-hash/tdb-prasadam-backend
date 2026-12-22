-- Local profile only. Existing rows are kept, so edited prices survive a rerun.
insert into temples (code, name, created_at, updated_at, created_by, updated_by)
values ('SABARIMALA', 'Sabarimala', now(), now(), 'sample', 'sample')
on conflict (code) do nothing;

insert into counters (temple_id, code, name, created_at, updated_at, created_by, updated_by)
select t.id, c.code, c.name, now(), now(), 'sample', 'sample'
from temples t, (values ('PAMBA', 'Pamba'), ('SANNIDHANAM', 'Sannidhanam')) as c (code, name)
where t.code = 'SABARIMALA'
on conflict do nothing;

insert into items (temple_id, name, price, created_at, updated_at, created_by, updated_by)
select t.id, i.name, i.price, now(), now(), 'sample', 'sample'
from temples t, (values ('Aravana', 100.00), ('Appam', 50.00)) as i (name, price)
where t.code = 'SABARIMALA'
on conflict do nothing;
