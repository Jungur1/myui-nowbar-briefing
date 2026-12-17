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
    bindings: {APP_TOKEN: token, TOKENS: JSON.stringify({[other]: "뮤이"})},
  }));
  const db = await mf.getD1Database("DB");
  for (const file of readdirSync("migrations").filter(f => f.endsWith(".sql")).sort()) {
    const sql = readFileSync("migrations/" + file, "utf8").replace(/--.*/g, "");
    for (const q of sql.split(";").filter(s => s.trim())) await db.prepare(q).run();
  }

  return mf;
}

const mf = await instance();
try {
  const preferences = (body, secret=token) => mf.dispatchFetch("https://local.test/api/preferences",{
    headers:{authorization:"Bearer "+secret,"content-type":"application/json"},
    method:body?"POST":"GET",body:body?JSON.stringify(body):undefined});
  const change={profile:{theme:"glass",scale:110},revision:0,cadence:3,retention:14};
  assert.equal((await preferences(null,other)).status,403);
  assert.equal((await preferences({...change,profile:{token:"secret"}})).status,400);
  assert.equal((await preferences(change)).status,200);
  assert.equal((await preferences(change)).status,409);
  assert.equal((await (await preferences()).json()).profile.scale,110);
  assert.equal((await preferences({...change,revision:1})).status,200);
  for(const date of ["2026-12-01","2026-12-02","2026-12-04"]) {
    await (await mf.getWorker()).scheduled({scheduledTime:Date.parse(date+"T06:00Z")});
  }
  const kv=await mf.getKVNamespace("TODO_BACKUPS");
  assert.equal((await kv.list()).keys.length,2);
  const request = async (body) => {
    const response = await mf.dispatchFetch("https://local.test/api/journals", {
      method:"POST", headers:{...auth,"content-type":"application/json"}, body:JSON.stringify(body)
    });
    assert.equal(response.status,200);
    return response.json();
  };
  const date = "2026-12-17";
  const write = (note,revision) => request({changes:[{date,note,revision}]});
  assert.equal((await write("시작",0)).saved.length,1);
  const first = (await request({})).entries[0];
  assert.equal(first.note,"시작");
  assert.equal((await write("완료",first.revision)).saved[0].revision,2);
  const stale = await write("이전 기기의 편집",first.revision);
  assert.equal(stale.saved.length,0);
  assert.equal(stale.entries[0].note,"완료");
  console.log("일기 동기화 및 동시 편집 보호 통과");
  process.env.TODO_BASE="https://local.test";
  process.env.TODO_TOKEN=other;
  process.env.TODO_APP_TOKEN=token;
  const originalFetch = globalThis.fetch;
  globalThis.fetch = (url,init) => String(url).startsWith("https://local.test/")
    ? mf.dispatchFetch(url,init) : originalFetch(url,init);
  try { await import("./e2e.mjs"); } finally { globalThis.fetch=originalFetch; }
} finally {
  await mf.dispose();
}
