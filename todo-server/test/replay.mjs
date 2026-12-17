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
  // Simulate committed writes whose responses never reached the device.
  const today = "2026-12-18";
  const rows = Array.from({length:350},(_,i)=>({id:"retry-"+i,title:"item "+i,date:today,done:i%2===0,priority:false,routine:false}));
  async function sync(upserts) {
    const resp=await mf.dispatchFetch("https://local.test/api/sync",{method:"POST",headers:{...auth,"content-type":"application/json"},body:JSON.stringify({today,planner:true,calendar:true,scoped:true,upserts,deletes:[]})});
    const data=await resp.json();
    assert.equal(resp.status,200);
    assert.deepEqual(data.applied.errors,[]);
    return data;
  }
  await sync(rows.slice(0,40));
  await sync(rows.slice(0,20));
  for(let i=0;i<350;i+=10) await sync(rows.slice(i,i+10));
  const after=await sync([]);
  assert.equal(after.todos.length,350);
  assert.equal(new Set(after.todos.map(t=>t.id)).size,350);
  assert.equal(after.todos.filter(t=>t.done).length,175);
  console.log("Retry after lost replies: 350 unique rows, 175 done, no duplicate IDs");
} finally { await mf.dispose(); }
