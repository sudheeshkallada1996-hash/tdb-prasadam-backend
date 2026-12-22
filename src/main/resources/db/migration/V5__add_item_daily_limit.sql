-- Applies to every collection date that has no limit of its own in daily_stock. Null means unlimited.
alter table items add column daily_limit integer check (daily_limit >= 0);
