import assert from "node:assert/strict";
import { readFileSync, readdirSync } from "node:fs";
import { Miniflare, convertV4MiniflareOptions } from "miniflare";

const token = "test-only-token-0123456789";
const other = "other-client-0123456789";
const auth = {authorization: "Bearer " + token};
async function instance() {
  const mf = new Miniflare(convertV4MiniflareOptions({
    modules: ["src/index.js", "src/backup.js", "src/schedule.js"].map(path => ({type: "ESModule", path})),
    compatibilityDate: "2026-12-01",
    d1Databases: ["DB"], kvNamespaces: ["TODO_BACKUPS"],
    bindings: {APP_TOKEN: token, TOKENS: JSON.stringify({[other]: "other"})},
  }));
  const db = await mf.getD1Database("DB");
  for (const file of readdirSync("migrations").filter(f => f.endsWith(".sql")).sort()) {
    const sql = readFileSync("migrations/" + file, "utf8").replace(/--.*/g, "");
    for (const q of sql.split(";").filter(s => s.trim())) await db.prepare(q).run();
  }
  const api = (suffix = "", body, headers = auth) =>
    mf.dispatchFetch("https://local.test/api/backup" + suffix,
      {headers, method: body ? "POST" : "GET", body});
  return {mf, db, api};
}

const src = await instance();
const dst = await instance();
try {
  assert.equal((await src.api("", null, {})).status, 401);
  assert.equal((await src.api("?key=" + token, null, {})).status, 403);
  assert.equal((await src.api("", null, {authorization: "Bearer " + other})).status, 403);
  const seed = (db, id, title, deleted = 0) => db.prepare(
    "INSERT INTO todos(id,title,date,created_at,updated_at,updated_by,deleted) VALUES(?,?,'',1,2,?,?)"
  ).bind(id,title,token,deleted).run();
  await seed(src.db, "live", "한글\n복원");
  await seed(src.db, "gone", "deleted-private", 1);
  await src.db.prepare("UPDATE todos SET reminder=?,details=?,routine=1,completed_on='2026-12-17' WHERE id='live'")
    .bind('["2026-12-17 06:00"]','{"weekdays":[1,3],"rule":{"kind":"MONTHLY","start":"2026-12-01","end":"2027-01-31","interval":1,"days":[1,15]},"steps":[{"label":"작업","checked":true}],"elapsed":500}').run();
  await src.db.prepare("CREATE TABLE IF NOT EXISTS list_colors(name TEXT PRIMARY KEY,color INTEGER NOT NULL)").run();
  await src.db.prepare("INSERT INTO list_colors VALUES('학교',5)").run();
  await src.db.prepare("INSERT INTO journals VALUES('2026-12-17','일기',3)").run();
  await src.db.prepare("CREATE TABLE settings(token TEXT)").run();
  await src.db.prepare("INSERT INTO settings VALUES(?)").bind(other).run();
  await src.db.prepare("WITH RECURSIVE n(i) AS (VALUES(1) UNION ALL SELECT i+1 FROM n WHERE i<4313) " +
    "INSERT INTO todos(id,title,date,created_at,updated_at,memo) SELECT 'id'||i,'할 일 '||i,'2026-12-17',1,2,printf('%0128d',i) FROM n").run();
  const res = await src.api();
  const body = await res.text();
  assert.equal(res.status, 200, body.slice(0,100));
  assert.equal(res.headers.get("cache-control"), "no-store");
  for (const value of [token, other, "deleted-private", "updated_by"]) assert(!body.includes(value));
  const original = JSON.parse(body);
  assert.equal(original.data.todos.length, 4314);
  assert(Buffer.byteLength(body) > 1024 * 1024);
  console.log("export ok", original.data.todos.length, Buffer.byteLength(body), "bytes");
  const scheduled = await (await src.mf.getWorker()).scheduled({scheduledTime: Date.parse("2026-12-16T18:15Z")});
  assert.equal(scheduled.outcome, "ok");
  const stored = await (await src.api("?day=2026-12-17")).text();
  assert.deepEqual(JSON.parse(stored).data.todos, original.data.todos);
  assert.equal((await src.api("?day=2026-12-18")).status, 404);
  assert.equal((await dst.api("", body)).status, 400);
  assert.equal((await dst.api("?mode=import", body.replace("한글","변경"))).status, 400);
  assert.equal((await dst.api("?mode=import", "{")).status, 400);
  assert.equal((await dst.api("?mode=import", body.replace('"elapsed":500','"token":"unsafe"'))).status, 400);
  const preview = await (await dst.api("?mode=preview", stored)).json();
  assert.deepEqual(preview, {applied:false,todos:4314,list_colors:1,journals:1,skipped:0});
  assert.equal((await dst.db.prepare("SELECT count(*) AS n FROM todos").first()).n, 0);
  await dst.db.prepare("CREATE TABLE guard(enabled INTEGER)").run();
  await dst.db.prepare("INSERT INTO guard VALUES(1)").run();
  await dst.db.prepare("CREATE TRIGGER stop_import BEFORE INSERT ON journals WHEN (SELECT enabled FROM guard)=1 " +
    "BEGIN SELECT RAISE(ABORT,'intentional rollback'); END").run();
  assert.equal((await dst.api("?mode=import", stored)).status, 500);
  assert.equal((await dst.db.prepare("SELECT count(*) AS n FROM todos").first()).n, 0);
  await dst.db.prepare("UPDATE guard SET enabled=0").run();
  const apply = await (await dst.api("?mode=import", stored)).json();
  assert.deepEqual(apply, {...preview, applied:true});
  const recovered = await (await dst.api()).json();
  for (const t of ["todos","journals","list_colors"]) assert.deepEqual(recovered.data[t], original.data[t]);
  await dst.db.prepare("UPDATE todos SET title='보존' WHERE id='live'").run();
  await dst.db.prepare("UPDATE todos SET deleted=1 WHERE id='id1'").run();
  assert.equal((await (await dst.api("?mode=import", body)).json()).skipped, 4316);
  assert.equal((await dst.db.prepare("SELECT title FROM todos WHERE id='live'").first()).title,"보존");
  assert.equal((await dst.db.prepare("SELECT deleted FROM todos WHERE id='id1'").first()).deleted,1);
  for (const secret of [token, other, "Bearer ABCDEFGHIJK", "https://example.org/?key=private"]) {
    await src.db.prepare("UPDATE journals SET note=?").bind(secret).run();
    const result = await src.api();
    assert.equal(result.status,422);
    assert(!(await result.text()).includes(secret));
  }
  console.log("backup auth, scheduled KV, preview, tamper, round trip, conflict and secret checks passed");
} finally {
  await Promise.all([src.mf.dispose(), dst.mf.dispose()]);
}
