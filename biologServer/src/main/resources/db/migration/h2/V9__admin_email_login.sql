-- Switching authentication invalidates sessions issued with administrator passwords.
update auth_sessions set revoked = true where kind = 'ADMIN';
alter table admin_accounts drop column password_hash;
create table admin_login_codes (
    email varchar(254) primary key,
    code_hash varchar(100) not null,
    expires_at timestamp(6) with time zone not null,
    sent_at timestamp(6) with time zone not null,
    attempts integer not null default 0,
    used boolean not null default true
);
