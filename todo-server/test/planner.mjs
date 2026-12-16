import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";
import { TodoRepo } from "../src/index.js";
const db = new DatabaseSync(":memory:");
for (const migration of ["0001_init","0002_reminder","0004_details"]) db.exec(readFileSync(new URL("../migrations/"+migration+".sql",import.meta.url),"utf8"));
const repo = new TodoRepo({prepare(sql){
  const stmt=db.prepare(sql);
  return {bind(...args){return {
    first:()=>stmt.get(...args), all:()=>({results:stmt.all(...args)}), run:()=>stmt.run(...args)
  }}};
}});
const {id}=await repo.add({title:"첫 항목",date:null,memo:"기존"},"test");
assert.equal((await repo.list()).todos.length,0);
assert.equal((await repo.list({scope:"backlog"})).todos[0].date,null);
for (const date of [repo.today(),"2099-12-31",null]) {
  const r=await repo.syncFromApp({planner:true,upserts:[{id,date,title:"수정",memo:"보존"}]},"app");
  assert.deepEqual(r.applied.errors,[]);
  assert.equal(r.todos[0].date,date);
  assert.equal(r.todos[0].memo,"보존");
}
console.log("planner OK");
