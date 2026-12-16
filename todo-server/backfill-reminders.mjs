import { readFileSync } from "node:fs";
import assert from "node:assert/strict";

// Generate a guarded SQLite statement from a private Markdown table.
const rows = [...readFileSync(process.argv[2], "utf8").matchAll(/^\| (.+?) \| (\d{4}-\d\d-\d\d) \| (\d\d:\d\d) \|/gm)];
assert.equal(rows.length, Number(process.argv[3]));
assert.ok(rows.length);
const quote = s => "'" + s.replaceAll("'", "''") + "'";
const values = rows.map(([,raw,date,time], i) => {
  const title = raw.replaceAll("\\|", "|");
  return "(" + [i,quote(title),quote(title.split("|")[0].trim()),quote(date),quote(date+" "+time)].join(",") + ")";
});
console.log(`WITH source(n,full,short,day,stamp) AS (VALUES ${values.join(",\n")}),
matches AS (
 SELECT n,id,stamp,count(*) OVER (PARTITION BY n) AS hits
 FROM source JOIN todos ON title IN (full,short)
 AND (date=day OR (routine=1 AND date<=day)) AND deleted=0
),
valid AS (SELECT * FROM matches WHERE hits=1),
combined AS (
 SELECT id,stamp FROM valid
 UNION SELECT t.id,j.value FROM todos t,json_each(t.reminder) j WHERE t.id IN (SELECT id FROM valid)
),
planned AS (
 SELECT id,json_group_array(stamp) AS times FROM (SELECT * FROM combined ORDER BY stamp) GROUP BY id
)
UPDATE todos SET reminder=(SELECT times FROM planned WHERE planned.id=todos.id),
 updated_at=unixepoch()*1000, updated_by='reminder-backfill'
WHERE id IN (SELECT id FROM planned) AND (SELECT count(*) FROM valid)=${rows.length}
 AND NOT EXISTS (SELECT 1 FROM planned WHERE json_array_length(times)>32)
RETURNING id,reminder;`);