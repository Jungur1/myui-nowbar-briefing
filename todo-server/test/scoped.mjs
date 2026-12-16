import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";
import { TodoRepo } from "../src/index.js";

const db = new DatabaseSync(":memory:");
for (const file of ["0001_init", "0002_reminder","0004_details"])
  db.exec(readFileSync(new URL("../migrations/"+file+".sql", import.meta.url), "utf8"));
const repo = new TodoRepo({prepare(sql) {
  const stmt = db.prepare(sql);
  return { run: () => stmt.run(), bind: (...args) => ({
    all: () => ({ results: stmt.all(...args) }),
    first: () => stmt.get(...args), run: () => stmt.run(...args)
  }) };
}}, "Asia/Seoul");
const sync = opts => repo.syncFromApp({today:"2026-12-17", calendar:true, scoped:true, ...opts}, "test");
const add = db.prepare("INSERT INTO todos(id,title,date,done,created_at,updated_at,deleted) VALUES(?,?,?,?,1,?,?)");
for (const [id,d,done] of [["past","01",1],["late","02",0],["mixed","02",1],["left","10",1],["right","24",0],["future","25",0]])
  add.run(id,id,"2026-12-"+d,done,1,0);
const initial = await sync({});
assert.deepEqual(initial.todos.map(t=>t.id).sort(), ["late","left","right"]);
const view = await sync({selected:"2026-12-01",month:"2026-12"});
assert.deepEqual(view.todos.map(t=>t.id),["past"]);
assert.equal(view.cursor, undefined);
assert.equal(view.days["2026-12-01"].completed,1);
assert.equal(view.days["2026-12-01"].remaining,0);
assert.equal(view.days["2026-12-02"].total,2);
assert.equal(view.days["2026-12-02"].categories["할 일"].remaining,1);
assert.equal(view.days["2026-12-03"],undefined);
add.run("new","new","2026-12-25",0,initial.cursor,0);
add.run("gone","gone","2026-12-25",0,initial.cursor,1);
const delta = await sync({since:initial.cursor});
assert.deepEqual(delta.todos.map(t=>t.id),["new"]);
assert.deepEqual(delta.tombstones,[{id:"gone",deleted_at:initial.cursor}]);
const next = await sync({today:"2026-12-18",since:initial.cursor,refreshWindow:true});
assert(next.todos.some(t=>t.id==="future"));
assert(next.todos.some(t=>t.id==="new"));
assert(!next.todos.some(t=>t.id==="left"));
repo.today = () => "2026-12-17";
for (const [id,date] of [["old","2025-06-01"],["today","2026-12-17"],["backlog",""],["daily","2026-12-01"]])
  add.run(id,id,date,0,1,0);
db.exec("UPDATE todos SET routine=1 WHERE id='daily'");
add.run("deleted","deleted","2025-01-01",0,1,1);
assert.deepEqual((await repo.list()).todos.map(t=>t.id).sort(), ["daily","today"]);
assert.deepEqual(await repo.list({scope:"past_count"}), {today:"2026-12-17",pastIncomplete:2});
for (const r of [await repo.list({date:"2025-06-01"}), await sync({selected:"2025-06-01"})])
  assert(r.todos.some(t=>t.id==="old" && !t.done));
console.log("Scoped sync OK");