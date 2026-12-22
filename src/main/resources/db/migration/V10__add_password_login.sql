-- Username and password sign-in. Both stay null for an account that signs in only by phone code.
alter table accounts
    add column username      varchar(32) unique check (username ~ '^[a-z0-9._-]{3,32}$'),
    add column password_hash varchar(100),
    add column failed_logins smallint    not null default 0,
    add column locked_until  timestamptz,
    add constraint accounts_login_complete check ((username is null) = (password_hash is null));
