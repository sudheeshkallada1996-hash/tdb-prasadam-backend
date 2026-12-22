-- Local profile only. One sign-in per role at Sabarimala, plus one ordinary user.
-- Usernames and passwords are in the README. The phone code is 123456.
insert into accounts (phone, full_name, created_at, updated_at, created_by, updated_by)
values ('+919000000001', 'Sample Admin', now(), now(), 'sample', 'sample'),
       ('+919000000002', 'Sample Manager', now(), now(), 'sample', 'sample'),
       ('+919000000003', 'Sample Counter Staff', now(), now(), 'sample', 'sample'),
       ('+919000000004', 'Sample Finance', now(), now(), 'sample', 'sample'),
       ('+919000000005', 'Sample User', now(), now(), 'sample', 'sample')
on conflict (phone) do nothing;

-- A role revoked through the API stays revoked.
insert into role_assignments (account_id, temple_id, role, created_at, updated_at, created_by, updated_by)
select a.id, t.id, s.role, now(), now(), 'sample', 'sample'
from (values ('+919000000001', 'ADMIN'),
             ('+919000000002', 'MANAGER'),
             ('+919000000003', 'COUNTER_STAFF'),
             ('+919000000004', 'FINANCE')) as s (phone, role)
join accounts a on a.phone = s.phone
join temples t on t.code = 'SABARIMALA'
where not exists (select 1 from role_assignments r
                  where r.account_id = a.id and r.temple_id = t.id and r.role = s.role);

-- Stored as BCrypt hashes. A login that already exists is left as it is.
update accounts a set username = s.username, password_hash = s.hash
from (values
    ('+919000000001', 'admin', '$2a$10$ehOkYVPgsZlUUf7Mota/jOw7fSvMbH2JwiCjDty3Afe10PjSrN3V.'),
    ('+919000000002', 'manager', '$2a$10$.Tpo4XccFUdsvi32UASp0eVUt41scdlb5dfI38BbYdOh/s4k4cqh.'),
    ('+919000000003', 'counter', '$2a$10$vJUIMWGEVVrOhQXTO1CXCeyA34OeWa9FwArf8VcYgwVIBMXWL/kQq'),
    ('+919000000004', 'finance', '$2a$10$j7JmuVQ7aSslBul6ZAA1DOuZAEE3forUqmu7X.WI7IvDmF.KyVuC6'),
    ('+919000000005', 'user', '$2a$10$ARKk/PXfS4J4MLy82wVAVOeJwLo2Fbizu00uzepWjiaAA2VD88irK')
) as s (phone, username, hash)
where a.phone = s.phone and a.username is null
  and not exists (select 1 from accounts other where other.username = s.username);
