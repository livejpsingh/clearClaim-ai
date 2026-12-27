create table if not exists event_outbox (
    event_id uuid primary key,
    event_type varchar(120) not null,
    payload jsonb not null,
    created_at timestamptz not null default now(),
    published_at timestamptz,
    publish_attempts integer not null default 0,
    last_error text
);

create index if not exists event_outbox_pending_idx
    on event_outbox (created_at)
    where published_at is null;
