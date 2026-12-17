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
db.exec("CREATE TABLE IF NOT EXISTS list_colors(name TEXT PRIMARY KEY,color INTEGER)");
const start="2028-02-01";
for (const [kind,days,expected] of [
 ["INTERVAL",[],[1,11,21]],["MONTHLY",[1,29,31],[1,29]],["YEARLY",[],[1]],
 ["BIWEEKLY",[1,2],[1,14,15,28,29]],["WEEKLY",[1],[7,14,21,28]]
]) {
 db.exec("DELETE FROM todos");
 const rule={kind,start,end:"2028-02-29",interval:10,days};
 const task=await repo.add({title:kind,date:start,routine:true,details:{rule}},"test");
 await repo.update(task.id,{details:{status:"old client"}},"test");
 const monthly=await repo.monthCounts("2028-02");
 for(let n=1;n<=29;n++){
   const date=start.slice(0,8)+String(n).padStart(2,"0");
   assert.equal(monthly[date]?.total??0,+expected.includes(n),kind+date);
   assert.equal((await repo.list({date})).todos.length,+expected.includes(n),kind+date);
 }
 assert.equal((await repo.list({date:"2028-03-01"})).todos.length,0);
 await assert.rejects(()=>repo.add({title:kind,details:{rule:{...rule,interval:0}}},"test"));
}
console.log("schedule OK");
