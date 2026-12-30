create table if not exists file
(
    id           uuid               default gen_random_uuid() unique not null,
    name         varchar   not null,
    content_type varchar   not null,
    data         bytea     not null,
    created_at   timestamp not null default now()
);

create index if not exists idx_file_name on file (name);
create index if not exists idx_file_content_type on file (content_type);