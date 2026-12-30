create table if not exists image
(
    id           uuid default gen_random_uuid() unique not null,
    name         varchar                               not null,
    content_type varchar                               not null check ( content_type like 'image/%'),
    data         bytea                                 not null
);

create index if not exists idx_image_name on image (name);
create index if not exists idx_image_content_type on image (content_type);