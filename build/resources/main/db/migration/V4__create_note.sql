create table if not exists note
(
    id          uuid               default gen_random_uuid() unique not null,
    title       varchar   not null,
    description text      not null,
    created_at  timestamp not null default now(),
    time        timestamp not null check ( time > created_at ),
    identity_id uuid references identity (id) on delete cascade on update cascade,
    image_id    uuid unique references image (id) on delete set null on update cascade
);

create index if not exists idx_note_title on note (title);
create index if not exists idx_note_description on note (description);
create index if not exists idx_note_created_at on note (created_at);
create index if not exists idx_note_time on note (time);