import { SQL } from "bun";

export const sql = new SQL(process.env.DATABASE_URL ?? "postgres://skhron:skhron@localhost:5432/skhron", { max: 10 });

const schema = `
create table if not exists users (
  id uuid primary key,
  name text not null,
  password text not null,
  is_admin boolean not null default false,
  created_at bigint not null
);
create unique index if not exists users_name on users (lower(name));

create table if not exists sessions (
  token text primary key,
  user_id uuid not null references users on delete cascade,
  seen_at bigint not null
);
create index if not exists sessions_user on sessions (user_id);

create table if not exists invites (
  code text primary key,
  created_by uuid not null references users on delete cascade,
  created_at bigint not null
);

create table if not exists places (
  id uuid primary key,
  owner_id uuid not null references users on delete cascade,
  type text not null,
  title text not null,
  description text not null default '',
  lat double precision not null,
  lon double precision not null,
  access text not null,
  danger int not null,
  hazards text not null default '',
  visibility text not null,
  created_at bigint not null,
  updated_at bigint not null
);
create index if not exists places_owner on places (owner_id);

-- Ids only, so that an outdated phone can't bring a deleted place back.
create table if not exists deleted_places (id uuid primary key);

create table if not exists photos (
  id uuid primary key,
  place_id uuid not null references places on delete cascade,
  created_at bigint not null
);
create index if not exists photos_place on photos (place_id);

create table if not exists comments (
  id uuid primary key,
  place_id uuid not null references places on delete cascade,
  user_id uuid not null references users on delete cascade,
  text text not null,
  created_at bigint not null
);
create index if not exists comments_place on comments (place_id, created_at desc);
create index if not exists comments_user on comments (user_id);

create table if not exists favorites (
  user_id uuid not null references users on delete cascade,
  place_id uuid not null references places on delete cascade,
  primary key (user_id, place_id)
);
create index if not exists favorites_place on favorites (place_id);

create table if not exists reports (
  id uuid primary key,
  place_id uuid not null references places on delete cascade,
  user_id uuid not null references users on delete cascade,
  reason text not null,
  created_at bigint not null
);
create index if not exists reports_place on reports (place_id);
create index if not exists reports_user on reports (user_id);
`;

export async function initDb() {
  for (let attempt = 1; ; attempt++) {
    try {
      await sql.unsafe(schema);
      return;
    } catch (e) {
      if (attempt >= 30) throw e;
      await Bun.sleep(1000);
    }
  }
}
