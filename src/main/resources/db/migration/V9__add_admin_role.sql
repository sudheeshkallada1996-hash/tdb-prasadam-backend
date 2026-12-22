alter table role_assignments drop constraint role_assignments_role_check;
alter table role_assignments add constraint role_assignments_role_check
    check (role in ('COUNTER_STAFF', 'MANAGER', 'FINANCE', 'ADMIN'));
