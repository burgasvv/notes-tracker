create table if not exists notification
(
    id          uuid               default gen_random_uuid() unique not null,
    note_id     uuid unique references note (id) on delete cascade on update cascade,
    description text      not null,
    created_at  timestamp not null default now(),
    is_read     boolean   not null default false
);

create index if not exists idx_notification_description on notification (description);
create index if not exists idx_notification_is_read on notification (is_read);
