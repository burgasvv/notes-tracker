
create table if not exists note_file (
    note_id uuid references note(id) on delete cascade on update cascade ,
    file_id uuid references file(id) on delete cascade on update cascade ,
    primary key (note_id, file_id)
);