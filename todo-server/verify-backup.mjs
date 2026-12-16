// Read-only production smoke test. No backup contents, credentials or URLs in output.
import {createHash} from "node:crypto";
import assert from "node:assert/strict";

async function main() {
  const token = process.env.TODO_APP_TOKEN || process.env.TODO_TOKEN;
  const base = new URL(process.env.TODO_BASE);
  assert(base.protocol === "https:" && base.href === base.origin + "/" && token?.length >= 16);
  const url = new URL("/api/backup", base);
  const headers = {authorization: "Bearer " + token};
  const day = process.argv[2];
  if (day) {
    assert(/^\d{4}-\d\d-\d\d$/.test(day));
    url.searchParams.set("day", day);
  }
  const options = {redirect: "error", signal: AbortSignal.timeout(60000)};
  const anonymous = await fetch(url, options);
  assert.equal(anonymous.status, 401);
  const download = await fetch(url, {...options, headers});
  console.log("GET", download.status);
  assert.equal(download.status, 200);
  assert.equal(download.headers.get("cache-control"), "no-store");
  const body = await download.text();
  assert(!body.includes(token));
  const {data, sha256} = JSON.parse(body);
  assert.equal(data.format, "todo-briefing/v1");
  assert.equal(createHash("sha256").update(JSON.stringify(data)).digest("hex"), sha256);
  const preview = await fetch(new URL("/api/backup?mode=preview", base), {
    ...options, method: "POST", headers: {...headers, "content-type":"application/json"}, body,
  });
  console.log("preview", preview.status);
  assert.equal(preview.status, 200);
  const counts = await preview.json();
  assert.equal(counts.applied, false);
  const total = data.todos.length + data.journals.length + data.list_colors.length;
  assert.equal(counts.todos + counts.list_colors + counts.journals + counts.skipped, total);
  if (!day) assert.equal(counts.skipped, total);
  console.log("verified", Buffer.byteLength(body), "bytes,", total, "rows,", counts.skipped, "existing");
}
main().catch(() => {
  console.error("Backup verification failed. Check TODO_BASE, app credentials, deployment and snapshot date.");
  process.exitCode = 1;
});
