import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";
import { TodoRepo } from "../src/index.js";

const db = new DatabaseSync(":memory:");
for (const name of ["0001_init", "0002_reminder","0004_details"])
  db.exec(readFileSync(new URL("../migrations/" + name + ".sql", import.meta.url), "utf8"));
const repo = new TodoRepo({
  prepare(sql) {
    const s = db.prepare(sql);
    return { bind: (...p) => ({
      first: () => s.get(...p), run: () => ({ meta: s.run(...p) }),
      all: () => ({ results: s.all(...p) })
    }) };
  }
});
const today = "2030-01-01", date = "2030-01-02", id = "sample-001";
const reminder = [date + " 08:00", "2030-01-03 08:00"];
await repo.add({id, title:"sample", date, reminder}, "test");
assert.equal((await repo.syncFromApp({today}, "app")).todos.length, 0);
const sync = upserts => repo.syncFromApp({today, includeReminders:true, upserts}, "app");
assert.deepEqual((await sync([{id, priority:true}])).todos[0].reminder, reminder);
await assert.rejects(repo.update(id, {reminder:date+" 24:00"}, "test"));
assert.equal((await sync([{id, reminder:null}])).todos.length, 0);
assert.equal((await repo.get(id)).reminder, null);
console.log("reminder OK");