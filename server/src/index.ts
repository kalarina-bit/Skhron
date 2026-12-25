import { mkdir, unlink } from "node:fs/promises";
import { initDb, sql } from "./db";
import { cleanJpeg } from "./jpeg";

const env = process.env;
const PHOTOS = env.PHOTOS_DIR ?? "./photos";
const SERVER_NAME = env.SERVER_NAME || "Skhron";
const REGISTRATION = ["open", "invite", "closed"].includes(env.REGISTRATION ?? "") ? env.REGISTRATION! : "invite";
const GUEST_READ = env.GUEST_READ === "true";
const TRUST_PROXY = env.TRUST_PROXY === "true";

const MAX_PHOTO = 8 * 1024 * 1024;
const MAX_JSON = 64 * 1024;
const MAX_PHOTOS_PER_PLACE = 12;
const MAX_PLACES_PER_USER = 2000;
const SESSION_TTL = 365 * 86400_000;

const TYPES = ["bunker", "tunnel", "drain", "factory", "building", "military", "medical", "mine", "manor", "roof", "rail", "entrance", "camp", "danger", "other"];
const ACCESS = ["open", "hard", "guarded", "closed", "gone"];
const HAZARDS = ["gas", "water", "collapse", "height", "radiation", "chemical", "electric", "dogs", "people"];
const VISIBILITY = ["public", "members", "private"];

type User = { id: string; name: string; admin: boolean };

/** Clients get an error code, the app shows the text in the user's language. */
class HttpError extends Error {
  constructor(readonly status: number, code: string) { super(code); }
}
const fail = (status: number, code: string): never => { throw new HttpError(status, code); };
const invalid = () => fail(400, "invalid");

const NO_STORE = { "Cache-Control": "no-store" };
const json = (data: unknown, status = 200) => Response.json(data, { status, headers: NO_STORE });
const ok = () => json({ ok: true });

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const uuid = (v: unknown): string => (typeof v === "string" && UUID.test(v) ? v : invalid());

function str(v: unknown, min: number, max: number): string {
  if (typeof v !== "string") return invalid();
  // PostgreSQL rejects null bytes.
  const s = v.replaceAll("\0", "").trim();
  return s.length >= min && s.length <= max ? s : invalid();
}
const num = (v: unknown, min: number, max: number): number => (typeof v === "number" && v >= min && v <= max ? v : invalid());
const oneOf = (v: unknown, allowed: string[]): string => (typeof v === "string" && allowed.includes(v) ? v : invalid());

async function body(req: Request): Promise<Record<string, unknown>> {
  const text = await req.text();
  if (text.length > MAX_JSON) return invalid();
  try {
    const data = JSON.parse(text);
    return data && typeof data === "object" && !Array.isArray(data) ? data : invalid();
  } catch { return invalid(); }
}

/** At most max attempts per key in 10 minutes. */
const attempts = new Map<string, { n: number; reset: number }>();
function limit(key: string, max: number) {
  const now = Date.now();
  const a = attempts.get(key);
  if (!a || a.reset < now) attempts.set(key, { n: 1, reset: now + 600_000 });
  else if (++a.n > max) fail(429, "too_many");
}

// ---------- Accounts ----------

const sha256 = (s: string) => new Bun.CryptoHasher("sha256").update(s).digest("hex");
const bearer = (req: Request) => {
  const h = req.headers.get("authorization");
  return h?.startsWith("Bearer ") ? h.slice(7) : null;
};

/** Verified sessions, kept for a minute to skip the database. */
const sessions = new Map<string, { user: User; until: number }>();

async function currentUser(req: Request): Promise<User | null> {
  const token = bearer(req);
  if (!token) return null;
  const now = Date.now();
  const hash = sha256(token);
  const cached = sessions.get(hash);
  if (cached && cached.until > now) return cached.user;
  const [row] = await sql`
    select u.id, u.name, u.is_admin, s.seen_at from sessions s join users u on u.id = s.user_id
    where s.token = ${hash} and s.seen_at > ${now - SESSION_TTL}`;
  if (!row) { sessions.delete(hash); return fail(401, "session"); }
  if (now - Number(row.seen_at) > 86400_000) await sql`update sessions set seen_at = ${now} where token = ${hash}`;
  const user = { id: row.id, name: row.name, admin: row.is_admin };
  sessions.set(hash, { user, until: now + 60_000 });
  return user;
}
const needUser = async (req: Request): Promise<User> => (await currentUser(req)) ?? fail(401, "session");
async function needAdmin(req: Request): Promise<User> {
  const u = await needUser(req);
  return u.admin ? u : fail(403, "forbidden");
}

async function startSession(user: User) {
  const token = Buffer.from(crypto.getRandomValues(new Uint8Array(32))).toString("base64url");
  await sql`insert into sessions (token, user_id, seen_at) values (${sha256(token)}, ${user.id}, ${Date.now()})`;
  return json({ token, user });
}

async function register(req: Request, ip: string) {
  limit(`reg:${ip}`, 20);
  const b = await body(req);
  const name = str(b.name, 2, 32);
  if (typeof b.password !== "string" || b.password.length < 8 || b.password.length > 200) fail(400, "password_short");
  const invite = typeof b.invite === "string" ? b.invite.trim().toUpperCase() : "";
  const password = await Bun.password.hash(b.password as string);
  const id = crypto.randomUUID();

  const user = await sql.begin(async (tx) => {
    // One registration at a time: only the very first user becomes the admin.
    await tx`select pg_advisory_xact_lock(7315)`;
    const [s] = await tx`select exists (select 1 from users) as any, exists (select 1 from users where lower(name) = lower(${name})) as taken`;
    if (s.taken) fail(409, "name_taken");
    if (s.any && REGISTRATION === "closed") fail(403, "closed");
    if (s.any && REGISTRATION === "invite") {
      const [used] = await tx`delete from invites where code = ${invite} returning code`;
      if (!used) fail(403, "bad_invite");
    }
    await tx`insert into users (id, name, password, is_admin, created_at) values (${id}, ${name}, ${password}, ${!s.any}, ${Date.now()})`;
    return { id, name, admin: !s.any };
  });
  return startSession(user);
}

const dummyHash = await Bun.password.hash(crypto.randomUUID());
const samePassword = (given: unknown, hash: string) => Bun.password.verify(typeof given === "string" && given && given.length <= 200 ? given : " ", hash);

async function login(req: Request, ip: string) {
  limit(`login:${ip}`, 30);
  const b = await body(req);
  const name = str(b.name, 1, 32);
  limit(`login:${ip}:${name.toLowerCase()}`, 10);
  const [row] = await sql`select id, name, password, is_admin from users where lower(name) = lower(${name})`;
  // Unknown names are verified too, so response time doesn't reveal who exists.
  const good = await samePassword(b.password, row?.password ?? dummyHash);
  if (!row || !good) fail(401, "bad_login");
  return startSession({ id: row.id, name: row.name, admin: row.is_admin });
}

async function logout(req: Request) {
  const hash = sha256(bearer(req) ?? "");
  await sql`delete from sessions where token = ${hash}`;
  sessions.delete(hash);
  return ok();
}

async function deleteMe(req: Request, ip: string) {
  const u = await needUser(req);
  limit(`del:${ip}`, 10);
  const b = await body(req);
  const [row] = await sql`select password from users where id = ${u.id}`;
  if (!row || !(await samePassword(b.password, row.password))) fail(403, "bad_password");
  const photos = await sql.begin(async (tx) => {
    const list = await tx`select ph.id from photos ph join places p on p.id = ph.place_id where p.owner_id = ${u.id}`;
    await tx`insert into deleted_places select id from places where owner_id = ${u.id} on conflict do nothing`;
    await tx`delete from users where id = ${u.id}`;
    return list;
  });
  for (const [k, v] of sessions) if (v.user.id === u.id) sessions.delete(k);
  changed();
  await removeFiles(photos.map((p: any) => p.id));
  return ok();
}

// ---------- Places ----------

const photoPath = (id: string) => `${PHOTOS}/${id}.jpg`;
const removeFiles = (ids: string[]) => Promise.all(ids.map((id) => unlink(photoPath(id)).catch(() => {})));

const canSee = (p: any, u: User | null) =>
  p.owner_id === u?.id || (p.visibility === "public" && (!!u || GUEST_READ)) || (p.visibility === "members" && !!u);

async function visiblePlace(id: string, u: User | null): Promise<any> {
  const [p] = await sql`select owner_id, visibility from places where id = ${id}`;
  return p && canSee(p, u) ? p : fail(404, "not_found");
}

/**
 * Ready gzipped lists. Every write bumps the version, which makes older lists stale.
 * The version is read before the query: a list can be newer than its version, never older.
 */
const boot = Date.now().toString(36);
let version = 0;
const changed = () => { version++; };
const lists = new Map<string, { version: number; gz: Promise<Uint8Array<ArrayBuffer>> }>();

async function buildList(uid: string | null) {
  // PostgreSQL builds the JSON, faster than decoding thousands of rows here.
  const [row] = await sql`
    select coalesce(json_agg(json_build_object(
      'id', p.id, 'type', p.type, 'title', p.title, 'description', p.description, 'lat', p.lat, 'lon', p.lon,
      'access', p.access, 'danger', p.danger, 'hazards', to_json(string_to_array(p.hazards, ',')), 'visibility', p.visibility,
      'ownerId', p.owner_id, 'ownerName', u.name, 'createdAt', p.created_at, 'updatedAt', p.updated_at,
      'photos', coalesce(ph.ids, '[]'::json), 'comments', coalesce(c.n, 0), 'favorite', f.place_id is not null
    )), '[]')::text as list
    from places p
    join users u on u.id = p.owner_id
    left join (select place_id, json_agg(id order by created_at, id) as ids from photos group by place_id) ph on ph.place_id = p.id
    left join (select place_id, count(*) as n from comments group by place_id) c on c.place_id = p.id
    left join favorites f on f.place_id = p.id and f.user_id = ${uid}::uuid
    where p.visibility = 'public' or p.owner_id = ${uid}::uuid or (p.visibility = 'members' and ${uid}::uuid is not null)`;
  return Bun.gzipSync(`{"places":${row.list}}`, { level: 4 });
}

async function listPlaces(req: Request) {
  const u = await currentUser(req);
  if (!u && !GUEST_READ) fail(401, "session");
  const key = u?.id ?? "";
  const etag = `W/"${boot}-${version}-${key}"`;
  const headers = { "Cache-Control": "private, no-cache", ETag: etag, Vary: "Authorization, Accept-Encoding" };
  // A proxy may recompress and change the W/ prefix, so it is ignored.
  if (req.headers.get("if-none-match")?.replace(/^W\//, "") === etag.slice(2)) return new Response(null, { status: 304, headers });

  let entry = lists.get(key);
  if (entry?.version !== version) {
    entry = { version, gz: buildList(u?.id ?? null) };
    const mine = entry;
    entry.gz.catch(() => { if (lists.get(key) === mine) lists.delete(key); });
    lists.delete(key);
    lists.set(key, entry);
    if (lists.size > 100) lists.delete(lists.keys().next().value!);
  }
  const gz = await entry.gz;
  const type = { "Content-Type": "application/json" };
  return req.headers.get("accept-encoding")?.includes("gzip")
    ? new Response(gz, { headers: { ...headers, ...type, "Content-Encoding": "gzip" } })
    : new Response(Bun.gunzipSync(gz), { headers: { ...headers, ...type } });
}

/** Creates or updates. The phone picks the id, so a retry after a lost connection is safe. */
async function putPlace(req: Request, id: string) {
  const u = await needUser(req);
  const b = await body(req);
  const type = oneOf(b.type, TYPES), title = str(b.title, 1, 120), description = str(b.description ?? "", 0, 5000);
  const lat = num(b.lat, -90, 90), lon = num(b.lon, -180, 180), danger = Math.round(num(b.danger, 1, 5));
  const access = oneOf(b.access, ACCESS), visibility = oneOf(b.visibility, VISIBILITY);
  const hazards = Array.isArray(b.hazards) ? [...new Set(b.hazards.map((h) => oneOf(h, HAZARDS)))].join(",") : "";
  const now = Date.now();

  const [s] = await sql`
    select exists (select 1 from deleted_places where id = ${id}) as gone, p.owner_id, p.visibility,
      case when p.id is null then (select count(*)::int from places where owner_id = ${u.id}) else 0 end as n
    from (select 1) one left join places p on p.id = ${id}`;
  if (s.gone) fail(410, "gone");
  if (s.owner_id) {
    if (!canSee(s, u)) fail(404, "not_found");
    if (s.owner_id !== u.id && !u.admin) fail(403, "forbidden");
    // The admin can edit any visible place, but only its author controls visibility.
    await sql`update places set type = ${type}, title = ${title}, description = ${description}, lat = ${lat}, lon = ${lon}, access = ${access},
      danger = ${danger}, hazards = ${hazards}, visibility = ${s.owner_id === u.id ? visibility : s.visibility}, updated_at = ${now} where id = ${id}`;
  } else {
    if (s.n >= MAX_PLACES_PER_USER) fail(403, "limit");
    await sql`insert into places (id, owner_id, type, title, description, lat, lon, access, danger, hazards, visibility, created_at, updated_at)
      values (${id}, ${u.id}, ${type}, ${title}, ${description}, ${lat}, ${lon}, ${access}, ${danger}, ${hazards}, ${visibility}, ${now}, ${now})
      on conflict (id) do nothing`;
  }
  changed();
  return ok();
}

async function deletePlace(req: Request, id: string) {
  const u = await needUser(req);
  const [p] = await sql`select owner_id, visibility from places where id = ${id}`;
  if (!p) return ok();
  if (!canSee(p, u)) fail(404, "not_found");
  if (p.owner_id !== u.id && !u.admin) fail(403, "forbidden");
  const photos = await sql.begin(async (tx) => {
    await tx`insert into deleted_places (id) values (${id}) on conflict do nothing`;
    const list = await tx`delete from photos where place_id = ${id} returning id`;
    await tx`delete from places where id = ${id}`;
    return list;
  });
  changed();
  await removeFiles(photos.map((x: any) => x.id));
  return ok();
}

async function setFavorite(req: Request, id: string, on: boolean) {
  const u = await needUser(req);
  if (on) {
    await visiblePlace(id, u);
    await sql`insert into favorites (user_id, place_id) values (${u.id}, ${id}) on conflict do nothing`;
  } else await sql`delete from favorites where user_id = ${u.id} and place_id = ${id}`;
  changed();
  return ok();
}

// ---------- Photos ----------

async function putPhoto(req: Request, id: string, url: URL) {
  const u = await needUser(req);
  const placeId = uuid(url.searchParams.get("place"));
  const [s] = await sql`
    select p.owner_id, p.visibility, (select place_id from photos where id = ${id}) as same,
      (select count(*)::int from photos where place_id = ${placeId}) as n
    from places p where p.id = ${placeId}`;
  if (!s || !canSee(s, u)) fail(404, "not_found");
  if (s.owner_id !== u.id) fail(403, "forbidden");
  if (s.same) return s.same === placeId ? ok() : invalid();
  if (s.n >= MAX_PHOTOS_PER_PLACE) fail(403, "limit");
  const clean = cleanJpeg(new Uint8Array(await req.arrayBuffer())) ?? fail(400, "bad_photo");
  await Bun.write(photoPath(id), clean);
  // The place may be deleted during the upload: no row then, so drop the file.
  const [saved] = await sql`insert into photos (id, place_id, created_at) select ${id}, id, ${Date.now()} from places where id = ${placeId}
    on conflict (id) do update set place_id = photos.place_id returning id`;
  if (!saved) { await removeFiles([id]); fail(404, "not_found"); }
  changed();
  return ok();
}

const photoPlace = async (id: string) =>
  (await sql`select p.owner_id, p.visibility from photos ph join places p on p.id = ph.place_id where ph.id = ${id}`)[0];

async function getPhoto(req: Request, id: string) {
  const u = await currentUser(req);
  const p = await photoPlace(id);
  const file = Bun.file(photoPath(id));
  if (!p || !canSee(p, u) || !(await file.exists())) fail(404, "not_found");
  return new Response(file, {
    headers: { "Content-Type": "image/jpeg", "Cache-Control": "private, max-age=31536000, immutable", "X-Content-Type-Options": "nosniff" },
  });
}

async function deletePhoto(req: Request, id: string) {
  const u = await needUser(req);
  const p = await photoPlace(id);
  if (!p) return ok();
  if (!canSee(p, u)) fail(404, "not_found");
  if (p.owner_id !== u.id && !u.admin) fail(403, "forbidden");
  await sql`delete from photos where id = ${id}`;
  changed();
  await removeFiles([id]);
  return ok();
}

// ---------- Comments and reports ----------

async function listComments(req: Request, placeId: string) {
  await visiblePlace(placeId, await currentUser(req));
  const rows = await sql`select c.id, c.text, c.created_at, c.user_id, u.name from comments c join users u on u.id = c.user_id
    where c.place_id = ${placeId} order by c.created_at desc limit 500`;
  return json({ comments: rows.map((c: any) => ({ id: c.id, text: c.text, createdAt: Number(c.created_at), userId: c.user_id, userName: c.name })) });
}

async function putComment(req: Request, id: string) {
  const u = await needUser(req);
  limit(`comment:${u.id}`, 60);
  const b = await body(req);
  const placeId = uuid(b.placeId), text = str(b.text, 1, 2000);
  await visiblePlace(placeId, u);
  await sql`insert into comments (id, place_id, user_id, text, created_at) values (${id}, ${placeId}, ${u.id}, ${text}, ${Date.now()}) on conflict do nothing`;
  changed();
  return ok();
}

async function deleteComment(req: Request, id: string) {
  const u = await needUser(req);
  const [c] = await sql`select user_id from comments where id = ${id}`;
  if (!c) return ok();
  if (c.user_id !== u.id && !u.admin) fail(403, "forbidden");
  await sql`delete from comments where id = ${id}`;
  changed();
  return ok();
}

async function report(req: Request, placeId: string) {
  const u = await needUser(req);
  limit(`report:${u.id}`, 20);
  const reason = str((await body(req)).reason, 1, 500);
  await visiblePlace(placeId, u);
  await sql`insert into reports (id, place_id, user_id, reason, created_at) values (${crypto.randomUUID()}, ${placeId}, ${u.id}, ${reason}, ${Date.now()})`;
  return ok();
}

async function listReports(req: Request) {
  await needAdmin(req);
  const rows = await sql`select r.id, r.reason, r.created_at, r.place_id, p.title, u.name from reports r
    join places p on p.id = r.place_id join users u on u.id = r.user_id order by r.created_at desc limit 200`;
  return json({ reports: rows.map((r: any) => ({ id: r.id, reason: r.reason, createdAt: Number(r.created_at), placeId: r.place_id, placeTitle: r.title, userName: r.name })) });
}

async function deleteReport(req: Request, id: string) {
  await needAdmin(req);
  await sql`delete from reports where id = ${id}`;
  return ok();
}

async function createInvite(req: Request) {
  const u = await needAdmin(req);
  // No look-alike characters. 32 of them, so the modulo stays unbiased.
  const abc = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  const code = Array.from(crypto.getRandomValues(new Uint8Array(10)), (x) => abc[x % 32]).join("");
  await sql`insert into invites (code, created_by, created_at) values (${code}, ${u.id}, ${Date.now()})`;
  return json({ code });
}

// ---------- Routes ----------

async function route(req: Request, ip: string): Promise<Response> {
  const url = new URL(req.url);
  const [, api, a, b, c] = url.pathname.split("/");
  if (api !== "api") return new Response(`${SERVER_NAME}\n`);

  switch (`${req.method} ${a}${b ? "/" + (a === "auth" ? b : c ? "id/" + c : "id") : ""}`) {
    case "GET places": return listPlaces(req);
    case "GET photos/id": return getPhoto(req, uuid(b));
    case "GET places/id/comments": return listComments(req, uuid(b));
    case "PUT places/id": return putPlace(req, uuid(b));
    case "DELETE places/id": return deletePlace(req, uuid(b));
    case "PUT places/id/favorite": return setFavorite(req, uuid(b), true);
    case "DELETE places/id/favorite": return setFavorite(req, uuid(b), false);
    case "POST places/id/report": return report(req, uuid(b));
    case "PUT photos/id": return putPhoto(req, uuid(b), url);
    case "DELETE photos/id": return deletePhoto(req, uuid(b));
    case "PUT comments/id": return putComment(req, uuid(b));
    case "DELETE comments/id": return deleteComment(req, uuid(b));
    case "POST auth/register": return register(req, ip);
    case "POST auth/login": return login(req, ip);
    case "POST auth/logout": return logout(req);
    case "GET me": return json(await needUser(req));
    case "DELETE me": return deleteMe(req, ip);
    case "GET reports": return listReports(req);
    case "DELETE reports/id": return deleteReport(req, uuid(b));
    case "POST invites": return createInvite(req);
    case "GET info": return json({ app: "skhron", name: SERVER_NAME, registration: REGISTRATION, guestRead: GUEST_READ });
    case "GET health": await sql`select 1`; return ok();
  }
  return fail(404, "not_found");
}

await mkdir(PHOTOS, { recursive: true });
await initDb();

const server = Bun.serve({
  port: Number(env.PORT ?? 8080),
  maxRequestBodySize: MAX_PHOTO,
  idleTimeout: 60,
  async fetch(req, srv) {
    // The proxy appends the last address, the others can be forged.
    const forwarded = TRUST_PROXY ? req.headers.get("x-forwarded-for")?.split(",").at(-1)?.trim() : null;
    try {
      return await route(req, forwarded || srv.requestIP(req)?.address || "?");
    } catch (e) {
      if (e instanceof HttpError) return json({ error: e.message }, e.status);
      console.error(req.method, new URL(req.url).pathname, e);
      return json({ error: "server" }, 500);
    }
  },
});
console.log(`${SERVER_NAME}: ${server.port}, registration=${REGISTRATION}, guests=${GUEST_READ}`);

setInterval(() => {
  const now = Date.now();
  for (const [k, v] of attempts) if (v.reset < now) attempts.delete(k);
  for (const [k, v] of sessions) if (v.until < now) sessions.delete(k);
}, 60_000);
const dropOldSessions = () => sql`delete from sessions where seen_at < ${Date.now() - SESSION_TTL}`.catch(console.error);
dropOldSessions();
setInterval(dropOldSessions, 86400_000);

for (const s of ["SIGTERM", "SIGINT"] as const) process.on(s, async () => { await server.stop(); await sql.close(); process.exit(0); });
