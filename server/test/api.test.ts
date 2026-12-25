// Run against a server with an empty database and REGISTRATION=invite: API=http://localhost:8790 bun test
// The first registered user becomes the admin.
import { expect, test } from "bun:test";

const API = `${process.env.API ?? "http://localhost:8080"}/api`;
const call = async (method: string, path: string, token?: string, data?: unknown) => {
  const raw = data instanceof Uint8Array;
  const r = await fetch(API + path, {
    method,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
    body: raw ? data : data === undefined ? undefined : JSON.stringify(data),
  });
  const type = r.headers.get("content-type") ?? "";
  return { status: r.status, body: type.includes("json") ? await r.json() as any : new Uint8Array(await r.arrayBuffer()) as any };
};
const place = (over = {}) => ({ type: "bunker", title: "Бомбоубежище", description: "Вход со двора", lat: 54.68, lon: 25.28, access: "hard", danger: 3, hazards: ["water", "gas"], visibility: "members", ...over });
// Tiny JPEG with EXIF and trailing data.
const seg = (m: number, d: string) => [0xff, m, 0, d.length + 2, ...Buffer.from(d)];
const jpeg = new Uint8Array([0xff, 0xd8, ...seg(0xe0, "JFIF"), ...seg(0xe1, "Exif-GPS-SECRET"), ...seg(0xda, "x"), 1, 0xff, 0, 2, 0xff, 0xd9, ...Buffer.from("TAIL")]);

let admin = "", user = "", third = "";
const id = crypto.randomUUID(), hidden = crypto.randomUUID(), photo = crypto.randomUUID();
const titles = async (t: string) => (await call("GET", "/places", t)).body.places.map((p: any) => p.id);

test("registration by invite", async () => {
  const pw = "password1";
  const a = await call("POST", "/auth/register", undefined, { name: "Шахтёр", password: pw });
  expect(a.body.user.admin).toBe(true);
  admin = a.body.token;
  expect((await call("POST", "/auth/register", undefined, { name: "Крот", password: pw })).status).toBe(403);
  const { code } = (await call("POST", "/invites", admin)).body;
  expect((await call("POST", "/auth/register", undefined, { name: "шахтёр", password: pw, invite: code })).status).toBe(409);
  const u = await call("POST", "/auth/register", undefined, { name: "Крот", password: pw, invite: code });
  expect(u.body.user.admin).toBe(false);
  user = u.body.token;
  expect((await call("POST", "/auth/register", undefined, { name: "Ещё", password: pw, invite: code })).status).toBe(403);
  const code2 = (await call("POST", "/invites", admin)).body.code;
  third = (await call("POST", "/auth/register", undefined, { name: "Третий", password: pw, invite: code2 })).body.token;
  expect((await call("POST", "/invites", user)).status).toBe(403);
  expect((await call("POST", "/auth/login", undefined, { name: "КРОТ", password: pw })).status).toBe(200);
  expect((await call("POST", "/auth/login", undefined, { name: "Крот", password: "wrong" })).status).toBe(401);
});

test("places and visibility", async () => {
  expect((await call("PUT", `/places/${id}`, user, place())).status).toBe(200);
  expect((await call("PUT", `/places/${id}`, user, place({ title: "Новое имя" }))).status).toBe(200);
  expect((await call("PUT", `/places/${hidden}`, user, place({ visibility: "private" }))).status).toBe(200);
  expect((await call("PUT", `/places/${crypto.randomUUID()}`, user, place({ lat: 99 }))).status).toBe(400);
  expect((await call("PUT", `/places/${crypto.randomUUID()}`, user, place({ hazards: ["x"] }))).status).toBe(400);
  expect((await titles(user)).sort()).toEqual([id, hidden].sort());
  expect(await titles(third)).toEqual([id]);
  expect(await titles(admin)).toEqual([id]);
  expect((await call("GET", "/places")).status).toBe(401);
  expect((await call("PUT", `/places/${id}`, third, place())).status).toBe(403);
  expect((await call("DELETE", `/places/${hidden}`, admin)).status).toBe(404);
  const p = (await call("GET", "/places", third)).body.places[0];
  expect(p.photos).toEqual([]);
  expect(p).toMatchObject({ title: "Новое имя", ownerName: "Крот", hazards: ["water", "gas"], danger: 3, favorite: false });
});

test("favorites, comments, reports", async () => {
  await call("PUT", `/places/${id}/favorite`, third);
  expect((await call("PUT", `/places/${hidden}/favorite`, third)).status).toBe(404);
  const c = crypto.randomUUID();
  for (let i = 0; i < 2; i++) await call("PUT", `/comments/${c}`, third, { placeId: id, text: "Был вчера, сухо" });
  expect((await call("GET", "/places", third)).body.places[0]).toMatchObject({ favorite: true, comments: 1 });
  expect((await call("GET", "/places", user)).body.places.find((p: any) => p.id === id).favorite).toBe(false);
  expect((await call("DELETE", `/comments/${c}`, user)).status).toBe(403);
  expect((await call("GET", `/places/${hidden}/comments`, third)).status).toBe(404);
  await call("POST", `/places/${id}/report`, third, { reason: "Действующий объект" });
  expect((await call("GET", "/reports", user)).status).toBe(403);
  expect((await call("GET", "/reports", admin)).body.reports[0].reason).toBe("Действующий объект");
});

test("photos lose metadata", async () => {
  expect((await call("PUT", `/photos/${photo}?place=${id}`, user, new Uint8Array([1, 2, 3]))).status).toBe(400);
  expect((await call("PUT", `/photos/${photo}?place=${id}`, third, jpeg)).status).toBe(403);
  for (let i = 0; i < 2; i++) expect((await call("PUT", `/photos/${photo}?place=${id}`, user, jpeg)).status).toBe(200);
  const got = await call("GET", `/photos/${photo}`, third);
  const text = Buffer.from(got.body).toString("latin1");
  expect(text).toContain("JFIF");
  expect(text).not.toContain("SECRET");
  expect(text).not.toContain("TAIL");
  expect((await call("GET", `/photos/${photo}`)).status).toBe(404);
});

test("list: empty hazards, version, 304", async () => {
  const get = (etag = "", enc = "gzip") => fetch(`${API}/places`, { headers: { Authorization: `Bearer ${user}`, "If-None-Match": etag, "Accept-Encoding": enc } });
  const extra = crypto.randomUUID();
  await call("PUT", `/places/${extra}`, user, place({ hazards: [] }));
  const first = await get();
  const etag = first.headers.get("etag")!;
  expect((await first.json() as any).places.find((p: any) => p.id === extra).hazards).toEqual([]);
  expect((await get(etag)).status).toBe(304);
  expect((await get(etag.replace("W/", ""))).status).toBe(304);
  expect((await (await get("", "identity")).json() as any).places.length).toBe(3);
  await call("DELETE", `/places/${extra}`, user);
  const after = await get(etag);
  expect(after.status).toBe(200);
  expect((await after.json() as any).places.length).toBe(2);
});

test("concurrent edits are not lost in the list", async () => {
  await Promise.all(Array.from({ length: 40 }, async (_, i) => {
    await call("PUT", `/places/${id}`, user, place({ title: `v${i}` }));
    await titles(third);
  }));
  await call("PUT", `/places/${id}`, user, place({ title: "последняя" }));
  expect((await call("GET", "/places", third)).body.places[0].title).toBe("последняя");
});

test("errors are codes", async () => {
  expect((await call("PUT", `/places/${id}`, user, place({ title: " " }))).body.error).toBe("invalid");
  expect((await call("PUT", "/places/abc", user, place())).body.error).toBe("invalid");
  expect((await call("GET", "/nope")).body.error).toBe("not_found");
  expect((await call("PUT", `/places/${id}`, user, new TextEncoder().encode("{"))).status).toBe(400);
});

test("sign-out ends the session at once", async () => {
  const t = (await call("POST", "/auth/login", undefined, { name: "Третий", password: "password1" })).body.token;
  expect((await call("GET", "/me", t)).status).toBe(200);
  await call("POST", "/auth/logout", t);
  expect((await call("GET", "/me", t)).status).toBe(401);
});

test("deletion", async () => {
  expect((await call("DELETE", `/places/${id}`, third)).status).toBe(403);
  expect((await call("DELETE", `/places/${id}`, admin)).status).toBe(200);
  expect((await call("PUT", `/places/${id}`, user, place())).status).toBe(410);
  expect((await call("GET", `/photos/${photo}`, user)).status).toBe(404);
  expect((await call("DELETE", "/me", user, { password: "wrong" })).status).toBe(403);
  expect((await call("DELETE", "/me", user, { password: "password1" })).status).toBe(200);
  expect((await call("GET", "/me", user)).status).toBe(401);
});
