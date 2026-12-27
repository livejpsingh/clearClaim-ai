create table if not exists user_profile (
    subject varchar(128) primary key,
    username varchar(120) not null,
    display_name varchar(160) not null,
    email varchar(254),
    job_title varchar(120) not null default '',
    phone varchar(40) not null default '',
    updated_at timestamptz not null default now()
);
