create table if not exists identity
(
    id         uuid                    default gen_random_uuid() unique not null,
    authority  varchar        not null,
    email      varchar unique not null check ( email ~* '^[A-Za-z0-9._+%-]+@[A-Za-z0-9.-]+[.][A-Za-z]+$' ),
    password   varchar        not null,
    phone      varchar unique not null check ( phone ~ '^\+[1-9]\d{9,14}$' ),
    status     boolean        not null default true,
    firstname  varchar        not null,
    lastname   varchar        not null,
    patronymic varchar        not null,
    image_id   uuid unique references image (id) on delete set null on update cascade
);

create index if not exists idx_identity_firstname on identity (firstname);
create index if not exists idx_identity_lastname on identity (lastname);
create index if not exists idx_identity_patronymic on identity (patronymic);